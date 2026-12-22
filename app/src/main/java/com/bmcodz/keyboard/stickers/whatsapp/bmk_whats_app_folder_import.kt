/*
 * BMKeyboard - WhatsApp sticker folder import
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.whatsapp

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.bmcodz.keyboard.stickers.ProcessedSticker
import com.bmcodz.keyboard.stickers.StickerImportResult
import com.bmcodz.keyboard.stickers.StickerMediaProcessor
import com.bmcodz.keyboard.stickers.StickerPack
import com.bmcodz.keyboard.stickers.StickerPackAdoption
import com.bmcodz.keyboard.stickers.StickerPackStore
import java.io.File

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

    /**
     * The largest file a folder import will open (v8.11). WhatsApp's own sticker files are a few tens
     * of kilobytes for a still and half a megabyte for an animation, so anything past this is not a
     * sticker: it is skipped instead of being decoded, which keeps a wide grant both quick and safe.
     */
    private const val MAX_STICKER_FILE_BYTES = 1L * 1024 * 1024
    private const val MAX_DEPTH = 3

    private class Entry(val name: String, val uri: Uri, val size: Long)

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
        /**
         * How far along the copy is: stickers read so far, and how many there are. Called on the
         * importing thread, so a screen that shows it must hand the numbers to the main thread.
         */
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): StickerImportResult {
        val resolver = context.contentResolver
        runCatching {
            resolver.takePersistableUriPermission(
                treeUri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        // v8.09: the folder can arrive either as a tree the user picked or as a document inside a
        // tree granted higher up (the one grant on Android/media). getDocumentId answers for both,
        // and walking from the folder itself is what keeps an import to that folder instead of the
        // whole of Android/media around it.
        val treeDocId = runCatching { DocumentsContract.getDocumentId(treeUri) }
            .recoverCatching { DocumentsContract.getTreeDocumentId(treeUri) }
            .getOrNull()
            ?: return StickerImportResult.Failed
        val folderName = runCatching {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            queryName(context, docUri)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: defaultName

        val entries = ArrayList<Entry>()
        runCatching {
            walk(context, treeUri, treeDocId, depth = 0, out = entries)
        }.onFailure { return StickerImportResult.Failed }
        return adopt(context, entries, store, folderName, source, now, normalize, onProgress)
    }

    /**
     * Imports a folder the app can read as a plain directory (v8.14). All-files access means no tree,
     * no picker and no provider query: the stickers are listed and copied like any other files.
     */
    fun importFolder(
        context: Context,
        folder: File,
        store: StickerPackStore,
        defaultName: String,
        source: String = StickerPack.whatsappSource(),
        now: Long = System.currentTimeMillis(),
        normalize: (ByteArray) -> ProcessedSticker? = { bytes ->
            (StickerMediaProcessor.process(bytes) as? StickerMediaProcessor.Result.Ok)?.sticker
        },
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): StickerImportResult {
        val entries = ArrayList<Entry>()
        collectFiles(folder, depth = 0, out = entries)
        if (entries.isEmpty()) return StickerImportResult.NoStickers(emptyList())
        return adopt(
            context, entries, store, folder.name.ifBlank { defaultName }, source, now, normalize, onProgress,
        )
    }

    /** The sticker files of a directory on disk, with the same size and depth guards as the tree walk. */
    private fun collectFiles(dir: File, depth: Int, out: MutableList<Entry>) {
        if (depth > MAX_DEPTH || out.size >= MAX_ENTRIES) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (out.size >= MAX_ENTRIES) return
            if (child.isDirectory) {
                collectFiles(child, depth + 1, out)
                continue
            }
            if (!isImage(child.name, "")) continue
            if (child.length() > MAX_STICKER_FILE_BYTES) continue
            out += Entry(child.name, Uri.fromFile(child), child.length())
        }
    }

    /** The last step both entry points share: the picture files of [entries] become one pack. */
    private fun adopt(
        context: Context,
        entries: List<Entry>,
        store: StickerPackStore,
        folderName: String,
        source: String,
        now: Long,
        normalize: (ByteArray) -> ProcessedSticker?,
        onProgress: (done: Int, total: Int) -> Unit,
    ): StickerImportResult {
        // Sorted, so the same folder always gives the same pack: the store keeps the first
        // MAX_STICKERS_PER_PACK and the rest are left out, and that cut must not move between imports.
        val chosenNames = stickerEntries(entries.map { it.name }).sorted()
        val chosen = chosenNames.mapNotNull { name -> entries.firstOrNull { it.name == name } }
        onProgress(0, chosen.size)
        var copied = 0
        val incoming = chosen.map { entry ->
            StickerPackAdoption.Incoming(
                label = entry.name.substringBeforeLast('.', entry.name),
                read = {
                    val bytes = readCapped(context, entry.uri, MAX_STICKER_FILE_BYTES)
                    copied++
                    onProgress(copied, chosen.size)
                    bytes
                },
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
            DocumentsContract.Document.COLUMN_SIZE,
        )
        context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            while (cursor.moveToNext() && out.size < MAX_ENTRIES) {
                val docId = cursor.getString(idCol) ?: continue
                val name = cursor.getString(nameCol) ?: continue
                val mime = cursor.getString(mimeCol).orEmpty()
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    walk(context, treeUri, docId, depth + 1, out)
                } else if (isImage(name, mime)) {
                    // A file too big to be a sticker is skipped without being opened (v8.10): the
                    // folder is WhatsApp's, but a picker grant can reach wider than expected and a
                    // video in it must not cost a read.
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    if (size > MAX_STICKER_FILE_BYTES) continue
                    out += Entry(name, DocumentsContract.buildDocumentUriUsingTree(treeUri, docId), size)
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
