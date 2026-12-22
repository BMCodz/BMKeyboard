/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.stickers

/** Storage and media limits shared by the store, archives and the converter. */
object StickerLimits {

    /** Largest source we will read at all; anything bigger is refused outright. */
    const val MAX_SOURCE_BYTES = 12L * 1024 * 1024

    /** Budget for a converted animation. Source animations are stored whole. */
    const val MAX_CONVERTED_ANIMATED_BYTES = 2 * 1024 * 1024

    /** Long edge a still sticker is kept at. */
    const val MAX_STILL_SIDE = 1024

    /** Budget for a still sticker in its own shape. */
    const val STILL_BUDGET_BYTES = 400 * 1024

    /** WhatsApp's sticker canvas. */
    const val TARGET_SIZE = 512

    /** WhatsApp's static sticker budget. */
    const val TARGET_BYTES = 100 * 1024

    /** WhatsApp's animated sticker budget, which a conversion aims at. */
    const val ANIMATED_TARGET_BYTES = 500 * 1024

    /** More frames than this is not a sticker; such a file is kept as a still. */
    const val MAX_ANIMATED_FRAMES = 150

    /** Zip-bomb guards: nothing legitimate comes close to either. */
    const val MAX_ARCHIVE_ENTRIES = 500
    const val MAX_ARCHIVE_BYTES = 64L * 1024 * 1024

    /** A text entry is a manifest or a title, never megabytes. */
    const val MAX_ARCHIVE_TEXT_BYTES = 256 * 1024
}
