/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.emoji

import android.content.Context
import android.graphics.Typeface
import com.bmcodz.keyboard.settings.Packs

/**
 * Where the emoji glyphs come from.
 *
 * The font is not in the APK: it is a pack the emoji panel offers (v7.9). Nothing outside this
 * file and [EmojiFonts] knows which font is in use, so an open emoji font can be added as one
 * more class and one line in [EmojiFonts.all], with Apple's kept as an option.
 */
interface EmojiFontProvider {
    /** Stable id (Settings, prefs, tests). */
    val id: String
    /** Name shown to the user. */
    val name: String
    /** Pack path in [Packs]; "" when the provider needs no download. */
    val packPath: String
    fun sizeMb(context: Context): Int
    /** True when the font can be used right now. */
    fun isAvailable(context: Context): Boolean
    /** Parses the font. Always called off the main thread. */
    fun load(context: Context): Typeface?
}

/** Apple's colour emoji: the font the iOS look is built on. */
class AppleEmojiFontProvider : EmojiFontProvider {
    override val id = "apple"
    override val name = "iOS Emoji"
    override val packPath = Packs.EMOJI_FONT

    override fun sizeMb(context: Context): Int = Packs.sizeMb(context, packPath)
    override fun isAvailable(context: Context): Boolean = Packs.isAvailable(context, packPath)

    override fun load(context: Context): Typeface? {
        val file = Packs.file(context, packPath) ?: return null
        return try {
            val tf = Typeface.createFromFile(file)
            // Some phones can't draw this font (blank cells = a "white page"): fall back to the
            // phone's own emoji rather than showing an empty grid.
            if (EmojiTextView.drawsEmoji(tf)) tf else Typeface.DEFAULT
        } catch (_: Exception) { Typeface.DEFAULT }
    }
}

object EmojiFonts {
    val apple = AppleEmojiFontProvider()

    /** Every provider the app knows about, in the order Settings would offer them. */
    val all: List<EmojiFontProvider> get() = listOf(apple)

    /**
     * The one in use. Moving to an open font as the default later is one more class plus this
     * line; nothing else in the keyboard reads [Packs.EMOJI_FONT] any more.
     */
    val current: EmojiFontProvider get() = apple
}
