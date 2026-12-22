/*
 * BM Keyboard - sticker data model
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers

/**
 * A single sticker inside a pack.
 *
 * The file it lives in is never taken from an import: [fileName] is built from [id] and [format]
 * when the sticker is written, so a pack cannot name a path outside its own folder.
 */
data class CustomSticker(
    val id: String,
    val fileName: String,
    /** What the stored bytes actually are, as reported by the decoder. */
    val mime: String,
    /** Shown to a screen reader, and offered as a suggestion once typed out. */
    val name: String = "",
    /**
     * The words and emoji this sticker can be found by. Written to the manifest as `emojis`, the
     * older key name that packs and `.wmstickers` files from before still use.
     */
    val keywords: List<String> = emptyList(),
    val animated: Boolean = false,
    /** The format the source was in, kept even when this device cannot draw it. */
    val format: StickerFormat = StickerFormat.fromMime(mime, animated),
    /** width over height, used to size the grid cell. A still sticker is 1f. */
    val aspectRatio: Float = 1f,
    /**
     * The sticker's sound file inside its own pack folder, empty when it has none (v7.85).
     *
     * WhatsApp plays this when the sticker is tapped, so a pack that carries sounds has to hand
     * them over with the pictures: `.opus` (Ogg/Opus) or `.m4a` (AAC), 10 seconds or less,
     * 256KB or less.
     */
    val soundFile: String = "",
    val addedAt: Long = 0L,
)

/**
 * A pack: a name, its stickers in order, and a note of where it came from.
 *
 * [source] is blank for a pack the user built, and one of `whatsapp`, `whatsapp_business`,
 * `telegram:<set>`, `signal:<pack id>` or `store:<id>` for one that arrived another way.
 */
data class StickerPack(
    val id: String,
    val name: String,
    val stickers: List<CustomSticker> = emptyList(),
    val createdAt: Long = 0L,
    val source: String = "",
) {
    companion object {
        /** Enough for the `telegram:` prefix plus the longest set name Telegram allows. */
        const val MAX_SOURCE_LENGTH = 80

        fun signalSource(packId: String): String = "signal:$packId"

        fun whatsappSource(): String = "whatsapp"

        fun whatsappBusinessSource(): String = "whatsapp_business"

        fun telegramSource(setName: String): String = "telegram:${setName.lowercase()}"
    }
}

/**
 * Sticker bytes that are ready to be written, as handed back by the media processor.
 *
 * It lives in this package, away from the processor, so the store and its tests never load
 * android.graphics.
 */
data class ProcessedSticker(
    val bytes: ByteArray,
    val mime: String,
    val format: StickerFormat = StickerFormat.fromMime(mime, false),
    val animated: Boolean = format.animated,
    val aspectRatio: Float = 1f,
    /**
     * Set when the source was animated and only its first frame survived re-encoding. The sticker
     * itself is usable, so this is something to mention to the user rather than an error. Formats
     * that keep their frames (APNG, TGS, WebM) are never flattened.
     */
    val flattened: Boolean = false,
) {
    // Callers compare these by identity: each one wraps a new byte array, and comparing arrays by
    // value is not what they mean. Say so explicitly instead of leaving the data-class default.
    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = System.identityHashCode(this)
}

/** The outcome of adding a sticker, in enough detail for the caller to explain it. */
sealed interface StickerAddResult {
    data class Added(val sticker: CustomSticker) : StickerAddResult
    data object PackMissing : StickerAddResult
    data object PackFull : StickerAddResult
    data object WriteFailed : StickerAddResult
}
