/*
 * BMKeyboard - WhatsApp sticker folder import
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.stickers.whatsapp

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import org.iosclone.keyboard.stickers.ProcessedSticker
import org.iosclone.keyboard.stickers.StickerImportResult
import org.iosclone.keyboard.stickers.StickerLimits
import org.iosclone.keyboard.stickers.StickerMediaProcessor
import org.iosclone.keyboard.stickers.StickerPack
import org.iosclone.keyboard.stickers.StickerPackAdoption
import org.iosclone.keyboard.stickers.StickerPackStore

/**
 * A WhatsApp sticker folder picked through the Storage Access Framework.
 *
 * WhatsApp keeps the stickers a user received under
 * `Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers`, one `.webp`
 * per sticker plus a tray image. Android 11+ will not let an app read that
 * folder by path, so the user picks it with `ACTION_OPEN_DOCUMENT_TREE` and
 * this reads it through [DocumentsContract]. No broad-storage permission is
 * requested, and nothing outside the tree the user picked is touched.
 *
 * The files are copied byte for byte; a WebP that already is a WhatsApp
 * sticker is not re-encoded. Only the tray icon and anything that is not an
 * image are left out.
 */
object WhatsAppFolderImport {

    private val TRAY_NAMES = setOf(
        "tray", "cover", "icon", "tray_icon", "trayicon", "tray_image",
    )

    private val IMAGE_EXTENSIONS = setOf("webp", "png", "gif", "jpg", "jpeg")

    /** A folder is a handful of stickers; this only stops a pathological tree. */
    private const val MAX_ENTRIES = 500
    private const val MAX_DEPTH = 3

    private class Entry(val name: String, val uri: Uri)

    /**
     * Imports every sticker picture in [treeUri] as one pack.
     *
     * Blocking: call off the main thread.
     */
    fun import(
        context: Context,
        treeUri: Uri,
        store: StickerPackStore,
        defaultName: String,
        source: String = StickerPack.whatsappSource(),
        now: Long = System.currentTimeMillis(),
        normalize: (ByteArray) -> ProcessedSticker? = { bytes ->
            (StickerMediaProcessor.process(bytes) as? StickerMediaProcessor.Result.Ok)?.sticker
        },
    ): StickerImportResult {
        val resolver = context.contentResolver
        runCatching {
            resolver.takePersistableUriPermission(
                treeUri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return StickerImportResult.Failed
        val folderName = runCatching {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            queryName(context, docUri)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: defaultName

        val entries = ArrayList<Entry>()
        runCatching {
            walk(context, treeUri, treeDocId, depth = 0, out = entries)
        }.onFailure { return StickerImportResult.Failed }
        if (entries.isEmpty()) return StickerImportResult.NoStickers(emptyList())

        val chosenNames = stickerEntries(entries.map { it.name })
        val chosen = chosenNames.mapNotNull { name -> entries.firstOrNull { it.name == name } }
        val incoming = chosen.map { entry ->
            StickerPackAdoption.Incoming(
                label = entry.name.substringBeforeLast('.', entry.name),
                read = { readCapped(context, entry.uri, StickerLimits.MAX_SOURCE_BYTES) },
            )
        }
        return StickerPackAdoption.adopt(
            store = store,
            name = folderName,
            source = source,
            incoming = incoming,
            now = now,
            normalize = normalize,
        )
    }

    private fun walk(context: Context, treeUri: Uri, parentDocId: String, depth: Int, out: MutableList<Entry>) {
        if (depth > MAX_DEPTH || out.size >= MAX_ENTRIES) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext() && out.size < MAX_ENTRIES) {
                val docId = cursor.getString(idCol) ?: continue
                val name = cursor.getString(nameCol) ?: continue
                val mime = cursor.getString(mimeCol).orEmpty()
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    walk(context, treeUri, docId, depth + 1, out)
                } else if (isImage(name, mime)) {
                    out += Entry(name, DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                }
            }
        }
    }

    private fun queryName(context: Context, uri: Uri): String? =
        context.contentResolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    /**
     * The image entries that are stickers, in the order supplied.
     *
     * The tray icon is left out by name, and — matching
     * [WaStickersFile.stickerEntries] — a lone PNG beside only WebPs is taken
     * for the tray WhatsApp asked for.
     */
    fun stickerEntries(names: Collection<String>): List<String> {
        val images = names.filter { extensionOf(it) in IMAGE_EXTENSIONS }
        val named = images.filterNot { baseNameOf(it) in TRAY_NAMES }
        val pngs = named.filter { extensionOf(it) == "png" }
        if (pngs.size == 1 && named.size > 1 && (named - pngs.single()).all { extensionOf(it) == "webp" }) {
            return named - pngs.single()
        }
        return named
    }

    private fun isImage(name: String, mime: String): Boolean =
        mime.startsWith("image/") || extensionOf(name) in IMAGE_EXTENSIONS

    private fun extensionOf(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\').substringAfterLast('.', "").lowercase()

    private fun baseNameOf(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').lowercase()

    private fun readCapped(context: Context, uri: Uri, limit: Long): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                total += n
                if (total > limit) return null
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        }
    }.getOrNull()
}
