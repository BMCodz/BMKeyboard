/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.theme

import android.content.Context
import android.content.res.Configuration

class KeyboardTheme(private val context: Context) {

    private val store = AppearanceStore(context)

    /** Stock light/dark palette for [mode], without user customisation. */
    fun resolveBase(mode: ThemeMode): ThemeColors = when (mode) {
        ThemeMode.LIGHT -> ThemeColors.Light
        ThemeMode.DARK -> ThemeColors.Dark
        ThemeMode.SYSTEM -> {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (night == Configuration.UI_MODE_NIGHT_YES) ThemeColors.Dark else ThemeColors.Light
        }
        ThemeMode.STORE -> {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (night == Configuration.UI_MODE_NIGHT_YES) ThemeColors.Dark else ThemeColors.Light
        }
    }

    /** Final palette: stock iOS colours with the user's theme/tint applied (if enabled). */
    fun resolveTheme(mode: ThemeMode): ThemeColors {
        val cfg = store.load()
        val prefs = com.bmcodz.keyboard.settings.KeyboardPreferences(context)
        return ThemeEngine.finish(ThemeEngine.apply(resolveBase(mode), cfg), cfg, prefs.blueAccents)
    }

    companion object {
        /**
         * The accent, applied to every surface that reads as "this is the active thing".
         *
         * [accent] is the colour he picked (0 = the stock iOS blue, which is lighter in dark
         * mode). Everything that used to be a fixed blue now follows it, and the label on the
         * action key flips to black on a light accent (yellow, green) instead of staying white
         * on a colour it cannot be read on.
         */
        fun withBlueAccents(t: ThemeColors, accent: Int = 0): ThemeColors {
            val blue = when {
                accent != 0 -> accent
                t.isDark -> 0xFF0A84FF.toInt()
                else -> 0xFF007AFF.toInt()
            }
            // Readable label on the action key for whatever accent he picked.
            val onAccent = if (ColorMath.luminance(blue) > 0.5) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            // The press feedback is the surface he sees most, so it carries the accent too: a
            // pressed key is its own pressed colour pulled toward the blue, keeping whatever
            // transparency the look already gave it (v7.15). Without this, turning Blue Accents
            // on left every ordinary key press grey, which is what he kept reporting.
            val press = if (t.isDark) 0.45f else 0.32f
            val pressed = ColorMath.withAlpha(
                ColorMath.mix(t.keyBackgroundPressed, blue, press),
                ColorMath.alpha(t.keyBackgroundPressed)
            )
            val pressedModifier = ColorMath.withAlpha(
                ColorMath.mix(t.modifierKeyBackgroundPressed, blue, press),
                ColorMath.alpha(t.modifierKeyBackgroundPressed)
            )
            return t.copy(
                accentBlue = blue,
                accentEnabled = true,
                returnKeyBlue = blue,
                returnKeyText = onAccent,
                gestureTrailColor = ColorMath.withAlpha(blue, 0x88),
                // The accent is also a fill: the pressed suggestion, the accent bar, the emoji
                // and sticker selection, and every glass button in the keyboard's own pages.
                // Tinting those too is what makes the setting visible everywhere, not only on
                // a Search/Go action key (v7.14).
                selectionFill = ColorMath.withAlpha(blue, if (t.isDark) 0x33 else 0x1F),
                trackpadHighlightColor = ColorMath.withAlpha(blue, if (t.isDark) 0x44 else 0x30),
                keyBackgroundPressed = pressed,
                modifierKeyBackgroundPressed = pressedModifier,
                // The suggestion the keyboard is about to use is the one filled surface in the
                // prediction bar; leaving it white made the bar look untouched (v7.15).
                suggestionAutocorrectBackground = ColorMath.withAlpha(
                    ColorMath.mix(t.suggestionAutocorrectBackground, blue, if (t.isDark) 0.22f else 0.14f),
                    ColorMath.alpha(t.suggestionAutocorrectBackground)
                )
            )
        }
    }

    fun appearance(): AppearanceConfig = store.load()
}
