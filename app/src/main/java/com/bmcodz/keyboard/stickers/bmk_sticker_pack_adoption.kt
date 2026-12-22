/*
 * BMKeyboard - sticker import
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers

import java.io.File
import java.security.MessageDigest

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

    /** The sound formats WhatsApp accepts, plus the ones a pack may still carry. */
    private val SOUND_EXTENSIONS = setOf("opus", "m4a", "ogg", "mp3")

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
        /**
         * The sticker's sound, when the source carried one (v7.85). [soundExtension] is the
         * extension WhatsApp will see, so it has to match the bytes: `opus` or `m4a`.
         */
        val sound: (() -> ByteArray?)? = null,
        val soundExtension: String = "",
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
            // v8.19: the ordinary WhatsApp folder and the Business one hold many of the same
            // stickers, so a WhatsApp import never stores a picture that is already there, and the
            // older copy of anything it does store is dropped afterwards.
            val whatsApp = source == StickerPack.whatsappSource() ||
                source == StickerPack.whatsappBusinessSource()
            val stored: MutableMap<Long, MutableList<Pair<String, File>>> =
                if (whatsApp) whatsAppStickersBySize(store) else HashMap()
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
                if (whatsApp && isAlreadyStored(stored, processed.bytes)) {
                    repairs += "\"${item.label}\" is already in another WhatsApp pack."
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
                // The sound is optional and never costs the sticker: a sound that cannot be
                // written leaves the picture in place, silent (v7.85).
                var soundName = ""
                val soundBytes = runCatching { item.sound?.invoke() }.getOrNull()
                val soundExt = item.soundExtension.lowercase().takeIf { it in SOUND_EXTENSIONS }
                if (soundBytes != null && soundBytes.isNotEmpty() && soundExt != null) {
                    val name = "$id.$soundExt"
                    val ok = runCatching { File(dir, name).writeBytes(soundBytes); true }.getOrDefault(false)
                    if (ok) soundName = name else repairs += "The sound of \"${item.label}\" could not be saved."
                }
                if (whatsApp) {
                    stored.getOrPut(processed.bytes.size.toLong()) { ArrayList() }
                        .add(packId to File(dir, fileName))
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
                    soundFile = soundName,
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
            if (whatsApp) removeOlderCopies(store, adopted)
            return StickerImportResult.Imported(adopted, repairs)
        } catch (e: Throwable) {
            // Registering the pack writes the store; a full disk or a half-written file must end as
            // "Import Failed", not as the app closing (v8.10).
            return StickerImportResult.Failed
        } finally {
            unadopted?.deleteRecursively()
        }
    }

    /** The WhatsApp stickers already stored, grouped by file size so only likely twins are hashed. */
    private fun whatsAppStickersBySize(store: StickerPackStore): MutableMap<Long, MutableList<Pair<String, File>>> {
        val out = HashMap<Long, MutableList<Pair<String, File>>>()
        for (pack in store.packs()) {
            if (!isWhatsAppSource(pack.source)) continue
            for (sticker in pack.stickers) {
                val file = store.fileFor(pack.id, sticker) ?: continue
                out.getOrPut(file.length()) { ArrayList() }.add(pack.id to file)
            }
        }
        return out
    }

    /** Whether [bytes] is already one of the WhatsApp stickers in [stored]. */
    private fun isAlreadyStored(stored: Map<Long, MutableList<Pair<String, File>>>, bytes: ByteArray): Boolean {
        val candidates = stored[bytes.size.toLong()] ?: return false
        val hash = sha256(bytes) ?: return false
        return candidates.any { (_, file) -> sha256(file) == hash }
    }

    /**
     * Drops the stickers in the older WhatsApp packs that [keep] now holds too. The pack just
     * imported wins, so importing the Business folder after the ordinary one leaves one copy of each
     * sticker instead of two.
     */
    private fun removeOlderCopies(store: StickerPackStore, keep: StickerPack) {
        val bySize = HashMap<Long, MutableSet<String>>()
        for (sticker in keep.stickers) {
            val file = store.fileFor(keep.id, sticker) ?: continue
            val hash = sha256(file) ?: continue
            bySize.getOrPut(file.length()) { HashSet() }.add(hash)
        }
        if (bySize.isEmpty()) return
        for (pack in store.packs()) {
            if (pack.id == keep.id || !isWhatsAppSource(pack.source)) continue
            val doomed = HashSet<String>()
            for (sticker in pack.stickers) {
                val file = store.fileFor(pack.id, sticker) ?: continue
                val hashes = bySize[file.length()] ?: continue
                val hash = sha256(file) ?: continue
                if (hash in hashes) doomed += sticker.id
            }
            if (doomed.isNotEmpty()) store.removeStickers(pack.id, doomed)
        }
    }

    private fun isWhatsAppSource(source: String): Boolean =
        source == StickerPack.whatsappSource() || source == StickerPack.whatsappBusinessSource()

    private fun sha256(bytes: ByteArray): String? = runCatching {
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun sha256(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()
}
