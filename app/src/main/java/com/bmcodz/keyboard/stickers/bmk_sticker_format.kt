/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.stickers

/**
 * The source format a sticker was imported as.
 *
 * A sticker's format is independent of whether this device can draw or send it
 * right now. Telegram `.tgs` (Lottie) and `.webm` (VP9 video) files are kept
 * byte for byte even on a device whose decoder is missing; the browser and the
 * send path decide how to present them, never whether to keep them.
 *
 * Static and animated WebP are distinct on purpose: the extension is the same,
 * but a still can be re-encoded while an animation must not be flattened by a
 * still-image pipeline.
 */
enum class StickerFormat(
    val mime: String,
    val extension: String,
    val animated: Boolean,
) {
    PNG("image/png", "png", false),
    JPEG("image/jpeg", "jpg", false),
    GIF("image/gif", "gif", true),
    WEBP("image/webp", "webp", false),
    ANIMATED_WEBP("image/webp", "webp", true),

    /** Animated PNG: Signal's sticker format. Kept whole; converted later. */
    APNG("image/apng", "png", true),

    /** Telegram's gzipped Lottie animation. Kept whole; drawn by Lottie. */
    TGS("application/x-tgsticker", "tgs", true),

    /** Telegram's VP9 video sticker, optionally with an alpha channel. */
    WEBM("video/webm", "webm", true),

    UNKNOWN("application/octet-stream", "bin", false),
    ;

    companion object {
        /**
         * Best-effort mapping for manifests written before [StickerFormat]
         * existed, or by another client that only stored a MIME type.
         */
        fun fromMime(mime: String, animated: Boolean): StickerFormat = when (mime.lowercase()) {
            "image/png" -> if (animated) APNG else PNG
            "image/jpeg", "image/jpg" -> JPEG
            "image/gif" -> GIF
            "image/webp" -> if (animated) ANIMATED_WEBP else WEBP
            "image/apng" -> APNG
            "application/x-tgsticker", "application/x-tgs", "application/gzip" -> TGS
            "video/webm" -> WEBM
            else -> UNKNOWN
        }

        fun fromName(name: String?): StickerFormat? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}
