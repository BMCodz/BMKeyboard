/*
 * BMKeyboard - sticker file import
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.stickers

import android.content.Context
import android.net.Uri
import org.iosclone.keyboard.stickers.whatsapp.WaStickersFile
import java.io.ByteArrayInputStream

/**
 * Opens a sticker pack file picked with `ACTION_OPEN_DOCUMENT` and imports it,
 * whichever of the two archive formats it is.
 *
 * `.wmstickers` and `.wastickers` are both ZIPs and providers report either as
 * `application/zip` or `application/octet-stream`, so the extension cannot be
 * trusted. The bytes are read once, the WhatsApp reader is tried first (it
 * checks for `title.txt`), and the app's own manifest reader takes the rest.
 * The whole file is capped before it is read; nothing larger is ever loaded.
 */
object StickerFileImport {

    val IMPORT_MIME_TYPES = arrayOf(
        "application/zip",
        "application/x-zip-compressed",
        "application/octet-stream",
        "application/wastickers",
        "application/x-wastickers",
        "*/*",
    )

    fun import(
        context: Context,
        uri: Uri,
        store: StickerPackStore,
        defaultName: String,
        now: Long = System.currentTimeMillis(),
        source: String = StickerPack.whatsappSource(),
    ): StickerImportResult {
        val bytes = readCapped(context, uri, StickerLimits.MAX_ARCHIVE_BYTES)
            ?: return StickerImportResult.Failed
        if (bytes.isEmpty()) return StickerImportResult.Failed

        val whatsapp = WaStickersFile.import(
            input = ByteArrayInputStream(bytes),
            store = store,
            defaultName = defaultName,
            now = now,
            source = source,
        )
        if (whatsapp !is StickerImportResult.NotAStickerPack) return whatsapp

        return StickerPackArchive.import(
            input = ByteArrayInputStream(bytes),
            store = store,
            defaultName = defaultName,
            now = now,
            sourceOverride = source,
        )
    }

    /** Reads at most [limit] bytes; null when the file cannot be read or is larger. */
    fun readCapped(context: Context, uri: Uri, limit: Long): ByteArray? = runCatching {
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
