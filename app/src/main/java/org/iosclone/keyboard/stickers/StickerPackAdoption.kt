/*
 * BMKeyboard - sticker import
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.stickers

import java.io.File

/**
 * The last step every sticker import shares: a list of pictures from somewhere
 * becomes a pack the store owns.
 *
 * Where the pictures come from is the caller's business (a `.wastickers`
 * archive, a SAF folder, the Store). What happens to them is the same either
 * way and lives here once: each one is normalised, written under a name
 * derived from a freshly generated sticker id, and the pack is registered only
 * when at least one of them survived.
 *
 * Original formats are preserved: [StickerMediaProcessor] keeps animated WebP,
 * GIF, APNG, TGS and WebM byte for byte and only re-encodes stills.
 */
object StickerPackAdoption {

    /**
     * One sticker on its way in. [read] returns the raw bytes, or null when the
     * source named a picture it no longer has. [label] is how a repair note
     * names it.
     */
    class Incoming(
        val label: String,
        val name: String = "",
        val keywords: List<String> = emptyList(),
        val read: () -> ByteArray?,
    )

    /**
     * Registers [incoming] as a new pack called [name], under a fresh id, so
     * importing the same thing twice can never collide with itself.
     *
     * [normalize] turns raw bytes into storable sticker bytes; the default runs
     * them through [StickerMediaProcessor].
     */
    fun adopt(
        store: StickerPackStore,
        name: String,
        source: String,
        incoming: List<Incoming>,
        now: Long = System.currentTimeMillis(),
        normalize: (ByteArray) -> ProcessedSticker? = { bytes ->
            (StickerMediaProcessor.process(bytes) as? StickerMediaProcessor.Result.Ok)?.sticker
        },
    ): StickerImportResult {
        if (incoming.isEmpty()) {
            return StickerImportResult.NoStickers(listOf("The source holds no sticker image."))
        }
        val packId = store.freePackId(now)
        val dir = store.packDir(packId) ?: return StickerImportResult.Failed
        // Cleared once the pack is registered; until then any exit path takes
        // the half-filled directory with it.
        var unadopted: File? = dir
        try {
            val repairs = ArrayList<String>()
            val kept = ArrayList<CustomSticker>()
            val taken = incoming.take(StickerPackStore.MAX_STICKERS_PER_PACK)
            if (incoming.size > taken.size) {
                repairs += "Kept the first ${StickerPackStore.MAX_STICKERS_PER_PACK} stickers; the rest were left out."
            }
            for (item in taken) {
                val bytes = runCatching { item.read() }.getOrNull()
                if (bytes == null) {
                    repairs += "\"${item.label}\" could not be read."
                    continue
                }
                val processed = runCatching { normalize(bytes) }.getOrNull()
                if (processed == null) {
                    repairs += "\"${item.label}\" is not an image this build can store."
                    continue
                }
                val id = StickerPackStore.newStickerId()
                val fileName = StickerPackStore.fileNameFor(id, processed.format)
                val written = runCatching {
                    File(dir, fileName).writeBytes(processed.bytes)
                    true
                }.getOrDefault(false)
                if (!written) {
                    repairs += "\"${item.label}\" could not be saved."
                    continue
                }
                kept += CustomSticker(
                    id = id,
                    fileName = fileName,
                    mime = processed.mime,
                    name = item.name.trim(),
                    keywords = item.keywords,
                    animated = processed.animated,
                    format = processed.format,
                    aspectRatio = processed.aspectRatio,
                    addedAt = now,
                )
            }
            if (kept.isEmpty()) {
                return StickerImportResult.NoStickers(repairs)
            }
            val pack = StickerPack(
                id = packId,
                name = name.trim().ifBlank { "Stickers" },
                stickers = kept,
                createdAt = now,
                source = source.take(StickerPack.MAX_SOURCE_LENGTH),
            )
            val adopted = store.adoptPack(pack) ?: return StickerImportResult.TooManyPacks
            unadopted = null
            return StickerImportResult.Imported(adopted, repairs)
        } finally {
            unadopted?.deleteRecursively()
        }
    }
}
