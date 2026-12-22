/*
 * BM Keyboard - where WhatsApp keeps its stickers
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.whatsapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import java.io.File
import com.bmcodz.keyboard.stickers.StickerPack
import com.bmcodz.keyboard.i18n.tr

/**
 * The folders WhatsApp writes sticker packs into, and the one grant that reaches all of them.
 *
 * Android 11 will not let an app read `Android/media/com.whatsapp/...` by path, so the folder has to
 * come through the Storage Access Framework. v8.09 takes that grant once, on `Android/media` — the
 * folder both WhatsApps live in — and then finds each sticker folder itself by name. That is what
 * makes the two rows independent: a row no longer depends on what the picker happened to return, so
 * the WhatsApp Business row can never read the ordinary WhatsApp folder, and neither row needs a
 * second trip through the picker.
 */
object WhatsAppFolderAccess {

    /** The provider that serves shared storage. */
    const val AUTHORITY = "com.android.externalstorage.documents"

    private const val PREFS = "bm_sticker_prefs"
    private const val ROOT_KEY = "wa_root_tree"
    private const val LEGACY_WHATSAPP = "wa_tree_whatsapp"
    private const val LEGACY_BUSINESS = "wa_tree_business"

    /** The folder the one grant is taken on: both WhatsApps keep their stickers inside it. */
    const val MEDIA_ROOT_DOC_ID = "primary:Android/media"

    /**
     * One place WhatsApp keeps stickers.
     *
     * [path] is the sticker folder as it sits under shared storage, below `Android/media`. Everything
     * else here is worked out from it, so there is one description of where the folder is and no
     * second list to drift out of step with it.
     */
    enum class Variant(
        val key: String,
        val title: String,
        /**
         * Every name WhatsApp has given its sticker folder, the one it uses now first (v8.16:
         * WhatsApp Business calls it "WhatsApp Business Stickers", checked on the phone).
         */
        val paths: List<String>,
    ) {
        WHATSAPP(
            key = "whatsapp",
            title = "WhatsApp",
            paths = listOf("com.whatsapp/WhatsApp/Media/WhatsApp Stickers"),
        ),
        BUSINESS(
            key = "business",
            title = tr("WhatsApp Business"),
            paths = listOf(
                "com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Stickers",
                "com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Stickers",
            ),
        );

        /** The same folders as they sat before Android 11 moved them under `Android/media`. */
        val legacyPaths: List<String>
            get() = paths.map { it.substringAfter('/') }

        /**
         * The folders' document ids, written out: shared storage names a folder by its path, so the
         * id needs no search. Where it sits now first, then where it sat before Android 11.
         */
        val documentIds: List<String>
            get() = paths.flatMap { path ->
                listOf("primary:Android/media/$path", "primary:" + path.substringAfter('/'))
            }

        /**
         * Every way down to a folder from a grant taken above it: the whole of shared storage,
         * `Android`, `Android/media`, the WhatsApp package, the app folder, its `Media` folder.
         */
        val candidates: List<List<String>>
            get() = paths.flatMap { path ->
                val full = listOf("Android", "media") + path.split("/")
                (0 until full.size).map { full.subList(it, full.size).toList() }
            }

        /** How to reach the `Media` folder, for the last-resort scan of what is inside it. */
        val mediaCandidates: List<List<String>>
            get() = paths.take(1).flatMap { path ->
                val full = listOf("Android", "media") + path.split("/").dropLast(1)
                (0 until full.size).map { full.subList(it, full.size).toList() }
            }

        /** The pack source a folder import under this variant is recorded with. */
        val source: String
            get() = when (this) {
                WHATSAPP -> StickerPack.whatsappSource()
                BUSINESS -> StickerPack.whatsappBusinessSource()
            }
    }

    /**
     * Whether the app may read shared storage by path (v8.14). With it, the sticker folder needs no
     * grant and no provider query: it is a directory like any other.
     */
    fun hasAllFilesAccess(): Boolean = runCatching {
        supportsAllFilesAccess() && Environment.isExternalStorageManager()
    }.getOrDefault(false)

    /** Whether this Android version has "All files access" at all (Android 11 and later). */
    fun supportsAllFilesAccess(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /**
     * The sticker folder as a plain directory, when all-files access is held and the folder is
     * there. Null means the caller should fall back to the Storage Access Framework.
     */
    fun directFolder(variant: Variant): File? {
        if (!hasAllFilesAccess()) return null
        val root = runCatching { Environment.getExternalStorageDirectory() }.getOrNull() ?: return null
        for (path in variant.paths) {
            File(root, "Android/media/$path").takeIf { it.isDirectory }?.let { return it }
        }
        for (path in variant.legacyPaths) {
            File(root, path).takeIf { it.isDirectory }?.let { return it }
        }
        return null
    }

    /** The system screen where "All files access" is switched on for this app. */
    fun allFilesAccessIntent(context: Context): Intent {
        val perApp = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:" + context.packageName),
        )
        val resolved = runCatching { context.packageManager.resolveActivity(perApp, 0) }.getOrNull()
        return if (resolved != null) perApp else Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
    }

    /**
     * Where the picker opens: the folder that holds both WhatsApps, so one tap on "Use this folder"
     * covers the pair. Falls back to the top of shared storage when that folder is not there.
     */
    fun initialDocumentUri(context: Context): Uri {
        val media = DocumentsContract.buildDocumentUri(AUTHORITY, MEDIA_ROOT_DOC_ID)
        if (isVisible(context, media)) return media
        return DocumentsContract.buildDocumentUri(AUTHORITY, "primary:")
    }

    /**
     * The tree the user granted, as long as the app still holds the grant. When this is not null an
     * import needs no picker at all.
     *
     * A grant taken by v8.06–v8.08 (one folder per WhatsApp) is accepted too, so an update does not
     * send the user back through the picker for a folder already chosen.
     */
    fun savedRoot(context: Context): Uri? {
        val prefs = prefs(context)
        prefs.getString(ROOT_KEY, null)?.let { saved ->
            val uri = runCatching { Uri.parse(saved) }.getOrNull()
            if (uri != null && holdsGrant(context, uri)) return uri
            prefs.edit().remove(ROOT_KEY).apply()
        }
        for (key in listOf(LEGACY_WHATSAPP, LEGACY_BUSINESS)) {
            val uri = prefs.getString(key, null)?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: continue
            if (holdsGrant(context, uri)) return uri
            prefs.edit().remove(key).apply()
        }
        return null
    }

    /** Remembers the granted tree, so the next import opens no picker. */
    fun rememberRoot(context: Context, tree: Uri) {
        prefs(context).edit()
            .putString(ROOT_KEY, tree.toString())
            .remove(LEGACY_WHATSAPP)
            .remove(LEGACY_BUSINESS)
            .apply()
    }

    /** Drops every remembered tree. */
    fun forgetRoot(context: Context) {
        prefs(context).edit()
            .remove(ROOT_KEY)
            .remove(LEGACY_WHATSAPP)
            .remove(LEGACY_BUSINESS)
            .apply()
    }

    /**
     * The sticker folder for [variant] as reached from [tree], or null when that WhatsApp has no
     * stickers folder on this phone yet.
     */
    fun resolveStickerFolder(context: Context, tree: Uri, variant: Variant): Uri? {
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return null
        // The grant may be the sticker folder itself.
        if (isOwnStickerFolder(treeDocId, variant)) return tree
        // v8.13: the folder's document id is known, so it is built and checked with one query instead
        // of being searched for. Walking down from the grant cost a provider round-trip per level and
        // left the screen on "Reading the folder…".
        for (docId in variant.documentIds) {
            if (!isUnder(treeDocId, docId)) continue
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
            if (isVisible(context, uri)) return uri
        }
        for (candidate in variant.candidates) {
            val docId = walk(context, tree, treeDocId, candidate) ?: continue
            return DocumentsContract.buildDocumentUriUsingTree(tree, docId)
        }
        // Last resort: reach the Media folder and take the folder in it whose name says stickers.
        // WhatsApp calls it "WhatsApp Stickers"; this only matters on a phone that calls it something
        // slightly different, and it is never reached on a normal one.
        for (parent in variant.mediaCandidates) {
            val mediaDocId = walk(context, tree, treeDocId, parent) ?: continue
            val child = childWhere(context, tree, mediaDocId) { name ->
                name.contains("sticker", ignoreCase = true) &&
                    !name.contains("backup", ignoreCase = true) &&
                    !name.contains("excluded", ignoreCase = true)
            } ?: continue
            return DocumentsContract.buildDocumentUriUsingTree(tree, child)
        }
        return null
    }

    /** Every sticker folder reachable from [tree], so one grant can answer for both WhatsApps. */
    fun findStickerFolders(context: Context, tree: Uri): Map<Variant, Uri> {
        val found = LinkedHashMap<Variant, Uri>()
        for (variant in Variant.values()) {
            val folder = resolveStickerFolder(context, tree, variant) ?: continue
            found[variant] = folder
        }
        return found
    }

    /**
     * Whether [tree] is a grant taken high enough to hold both WhatsApps (shared storage, `Android` or
     * `Android/media`). A grant like that is worth keeping even when one WhatsApp has no folder yet,
     * because the other one, and both later, are still reached through it.
     */
    fun isBroadRoot(tree: Uri): Boolean = runCatching {
        val id = normalize(DocumentsContract.getTreeDocumentId(tree))
        id == "primary/" || id == "primary" || id.endsWith("/android") || id.endsWith("/android/media")
    }.getOrDefault(false)

    /** Whether [docId] is the sticker folder [variant] imports from, where it sits now or before Android 11. */
    fun isOwnStickerFolder(docId: String, variant: Variant): Boolean {
        val id = normalize(docId)
        return variant.paths.any { path ->
            val now = path.lowercase()
            val before = path.substringAfter('/').lowercase()
            id == now || id.endsWith("/$now") || id == before || id.endsWith("/$before")
        }
    }

    /**
     * A document id with the volume's `primary:` written as a path separator, so a folder sitting at
     * the top of shared storage ("primary:WhatsApp/…") is compared like any other path instead of
     * being missed because a colon is where a slash usually is.
     */
    private fun normalize(docId: String): String =
        docId.lowercase().trimEnd('/').replace("primary:", "primary/")

    /** Whether [docId] is [treeDocId] itself or sits inside it, so the tree grant covers it. */
    private fun isUnder(treeDocId: String, docId: String): Boolean {
        val tree = treeDocId.lowercase().trimEnd('/')
        val id = docId.lowercase()
        return id == tree || id.startsWith(if (tree.endsWith(":")) tree else "$tree/")
    }

    private fun walk(context: Context, tree: Uri, fromDocId: String, names: List<String>): String? {
        var current = fromDocId
        for (name in names) {
            current = childNamed(context, tree, current, name) ?: return null
        }
        return current
    }

    private fun childNamed(context: Context, tree: Uri, parentDocId: String, name: String): String? =
        childWhere(context, tree, parentDocId) { it.equals(name, ignoreCase = true) }

    /** The first folder under [parentDocId] whose name [accept] takes. */
    private fun childWhere(
        context: Context,
        tree: Uri,
        parentDocId: String,
        accept: (String) -> Boolean,
    ): String? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        return runCatching {
            context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                var found: String? = null
                while (cursor.moveToNext()) {
                    val display = cursor.getString(nameCol) ?: continue
                    if (!accept(display)) continue
                    val mime = cursor.getString(mimeCol).orEmpty()
                    if (mime.isNotEmpty() && mime != DocumentsContract.Document.MIME_TYPE_DIR) continue
                    found = cursor.getString(idCol)
                    break
                }
                found
            }
        }.getOrNull()
    }

    private fun holdsGrant(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.persistedUriPermissions.any { it.isReadPermission && it.uri == uri }
    }.getOrDefault(false)

    /**
     * Whether a folder exists and the provider will answer for it. Best effort: a provider that
     * refuses the query makes this false, and the caller falls back to the usual starting point.
     */
    private fun isVisible(context: Context, folder: Uri): Boolean = runCatching {
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        context.contentResolver.query(folder, projection, null, null, null)?.use { it.moveToFirst() } ?: false
    }.getOrDefault(false)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
