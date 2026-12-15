/*
 * Derived from WMKeyboard (https://github.com/wasi-master/wmkeyboard).
 * Copyright (c) 2026 Wasi Master.
 * Licensed under the MIT License; see docs/STICKER_LICENSES.md.
 */
package org.iosclone.keyboard.stickers

/**
 * One sticker inside a user pack.
 *
 * [fileName] is always derived from [id] and [format] — never from anything
 * the user or an imported file supplied — so a hostile pack cannot point an
 * entry outside its own pack directory.
 */
data class CustomSticker(
    val id: String,
    val fileName: String,
    /** The MIME type the stored file really has. */
    val mime: String,
    /**
     * The sticker's title: what a screen reader calls it, and a word that
     * offers it while typing once it is typed out in full.
     */
    val name: String = "",
    /**
     * Words, phrases and emoji the sticker is found by. Stored under
     * `emojis` in the manifest, the name this list had when it only held
     * emoji tags; every `.wmstickers` file and older pack says that.
     */
    val keywords: List<String> = emptyList(),
    val animated: Boolean = false,
    /** The source format, preserved even when this device cannot draw it. */
    val format: StickerFormat = StickerFormat.fromMime(mime, animated),
    /** width/height, for grid cell sizing. Static stickers are always 1f. */
    val aspectRatio: Float = 1f,
    val addedAt: Long = 0L,
)

/** A user-created sticker pack: a name and an ordered list of stickers. */
data class StickerPack(
    val id: String,
    val name: String,
    val stickers: List<CustomSticker> = emptyList(),
    val createdAt: Long = 0L,
    /**
     * Where the pack was imported from, or blank for one the user built.
     * `signal:<pack id>`, `whatsapp`, `telegram:<set name>`.
     */
    val source: String = "",
) {
    companion object {
        /** Room for `telegram:` and the longest set name Telegram allows. */
        const val MAX_SOURCE_LENGTH = 80

        fun signalSource(packId: String): String = "signal:$packId"

        fun whatsappSource(): String = "whatsapp"

        fun whatsappBusinessSource(): String = "whatsapp_business"

        fun telegramSource(setName: String): String = "telegram:${setName.lowercase()}"
    }
}

/**
 * Sticker bytes ready to be written to disk, as produced by
 * [StickerMediaProcessor].
 *
 * Lives here rather than next to the processor so [StickerPackStore] and its
 * unit tests never have to touch android.graphics.
 */
data class ProcessedSticker(
    val bytes: ByteArray,
    val mime: String,
    val format: StickerFormat = StickerFormat.fromMime(mime, false),
    val animated: Boolean = format.animated,
    val aspectRatio: Float = 1f,
    /**
     * True when the source was an animation and these bytes are only its
     * first frame: an animation whose frames could not be re-encoded. The
     * sticker is good, so this is a thing to tell the user, not a failure.
     * Frame-preserving formats (APNG, TGS, WebM) are never flattened here.
     */
    val flattened: Boolean = false,
) {
    // Identity equality is what callers want (these wrap a fresh byte array
    // each time); the data-class default would compare arrays by reference
    // anyway, so spell it out to silence the warning.
    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = System.identityHashCode(this)
}

/** Why a sticker couldn't be added, so the caller can say something useful. */
sealed interface StickerAddResult {
    data class Added(val sticker: CustomSticker) : StickerAddResult
    data object PackMissing : StickerAddResult
    data object PackFull : StickerAddResult
    data object WriteFailed : StickerAddResult
}
