/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings

import android.content.Context
import com.bmcodz.keyboard.dictionary.DictionaryEngine

/**
 * 1.6.0 first run, with the tiny APK.
 * - New install: the Settings app shows the setup card (iOS emoji, word lists, Translate),
 *   nothing is downloaded until the user says yes.
 * - Update from 1.5.x: nothing about the setup changes. The emoji font used to be inside
 *   the app, so it comes back by itself (on Wi-Fi). Every language's word list and
 *   predictions download only when the user switches to that language.
 */
object FirstRun {
    const val FRESH = "fresh"
    const val FRESH_DONE = "fresh_done"
    const val UPGRADE = "upgrade"

    /** Call before anything writes settings (IME and Settings onCreate). */
    fun decide(context: Context, prefs: KeyboardPreferences = KeyboardPreferences(context)): String {
        prefs.setupV160.takeIf { it.isNotEmpty() }?.let { return it }
        val kind = if (prefs.hasEarlierSettings()) UPGRADE else FRESH
        prefs.setupV160 = kind
        // A new install starts with the tools in reach (v7.11): the ⋮ in the bar above the keys
        // opens the tools panel, and the tools key is on for when the keys-below bar is off.
        // Only a fresh install is touched; an existing phone keeps whatever it had.
        if (kind == FRESH) {
            prefs.toolsButtonInBar = true
            prefs.toolsKey = true
            // A new install starts at the normal size: width 100 and height 100, no side padding
            // and no bottom offset. A value left behind by an older build (or by the size slider
            // before it was fixed) is what made a first run open with an odd, half-width keyboard.
            prefs.keyboardHeightFactor = 1.0f
            prefs.keyboardWidthPercent = 100
            prefs.keyboardHorizontalBias = 0
            prefs.sidePaddingDp = 0
            prefs.bottomSpacingDp = 0
            prefs.spaceBelowPercent = 100
        }
        return kind
    }

    /** The setup card should show (new install, not answered yet). */
    fun needsSetup(prefs: KeyboardPreferences) = prefs.setupV160 == FRESH

    /** Packs the keyboards in use need. */
    fun languagePacks(prefs: KeyboardPreferences): List<String> =
        prefs.enabledLanguages.flatMap { DictionaryEngine.packsFor(it) }.distinct()

    /**
     * Brings back what an updated install had built in. Cheap to call often (keyboard
     * shown): only missing files are fetched.
     */
    fun restoreAfterUpdate(context: Context, prefs: KeyboardPreferences = KeyboardPreferences(context)) {
        if (prefs.setupV160 != UPGRADE) return
        // Language data is not restored here: it downloads when the user switches to the
        // language (the keyboard shows "Downloading…" then).
        // The emoji font is no longer fetched behind the user's back (v7.9): the emoji panel
        // asks for it, with its size, and nothing is downloaded until that tap.
    }

    /** The setup card's answer. */
    fun applySetup(context: Context, prefs: KeyboardPreferences, iosEmoji: Boolean, wordLists: Boolean, translate: Boolean,
                   done: (Boolean) -> Unit = {}) {
        prefs.iosEmojiFont = iosEmoji
        prefs.translationEnabled = translate
        prefs.setupV160 = FRESH_DONE
        val wanted = (if (wordLists) languagePacks(prefs) else emptyList()) + (if (iosEmoji) listOf(Packs.EMOJI_FONT) else emptyList())
        if (wanted.isEmpty()) { done(true); return }
        var left = wanted.size
        var allOk = true
        for (p in wanted) Packs.download(context, p) { ok ->
            if (!ok) allOk = false
            if (p == Packs.EMOJI_FONT && ok) com.bmcodz.keyboard.emoji.EmojiTextView.reset()
            if (--left == 0) done(allOk)
        }
    }
}
