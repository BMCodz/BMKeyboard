/*
 * BMKeyboard - sticker sending
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.stickers.send

/**
 * MIME types for outgoing sticker content, and the order to offer them in.
 *
 * The platform has no sticker flag: `commitContent`'s only documented flag is
 * the read grant, and the entire sticker-vs-image signal is the MIME string
 * matched against `EditorInfo.contentMimeTypes`. So "send as sticker" can only
 * mean "offer a sticker MIME first, and let the field fall back to a plain
 * image when it does not advertise one".
 *
 * [WHATSAPP_STICKER] is WhatsApp's private type. Notably WhatsApp advertises
 * this and *not* plain `image/webp`, so a WebP offered only as `image/webp` is
 * refused outright. Treat it as best-effort: it can change without notice,
 * hence the fallback chain rather than a hardcoded per-app rule.
 */
object MediaMime {

    const val WHATSAPP_STICKER = "image/webp.wasticker"
    const val WEBP = "image/webp"
    const val PNG = "image/png"
    const val GIF = "image/gif"
    const val JPEG = "image/jpeg"

    /** Types to offer for [mimeType], most preferred first. */
    fun candidates(mimeType: String): List<String> =
        if (mimeType == WEBP) listOf(WHATSAPP_STICKER, WEBP) else listOf(mimeType)

    /**
     * Whether an animated WebP should go out as a GIF, given what the field
     * took ([chosen], null when it takes none of the WebP types) and whether it
     * takes GIF.
     *
     * Only [WHATSAPP_STICKER] promises that the animation will play. A field
     * that merely lists `image/webp` may draw one frame, while a GIF plays
     * everywhere.
     */
    fun animatedGoesAsGif(chosen: String?, fieldTakesGif: Boolean): Boolean =
        fieldTakesGif && chosen != WHATSAPP_STICKER

    /**
     * Apps that take a still sticker only as a 512×512 square, by package.
     * Messenger offers plain [WEBP], so nothing it advertises gives it away.
     */
    private val SQUARE_STICKER_PACKAGES = setOf("com.facebook.orca", "com.facebook.mlite")

    /** Whether a sticker sent as [chosen] into [packageName] has to be square. */
    fun needsSquareSticker(chosen: String?, packageName: String?): Boolean =
        chosen == WHATSAPP_STICKER || (chosen == WEBP && packageName in SQUARE_STICKER_PACKAGES)

    /** File extension to store [mimeType] under. */
    fun extension(mimeType: String): String = when (mimeType) {
        GIF -> "gif"
        WEBP, WHATSAPP_STICKER -> "webp"
        PNG -> "png"
        else -> "jpg"
    }
}
