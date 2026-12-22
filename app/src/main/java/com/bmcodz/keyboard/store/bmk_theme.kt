/*
 * BMKeyboard - BMK Theme Store
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import com.bmcodz.keyboard.theme.ThemeColors

/**
 * Colour palette of a [BMKTheme]. Hex strings like "#1A0B2E".
 * All fields have sensible defaults so an empty BMKThemeColors() is valid.
 */
data class BMKThemeColors(
    val keyboardBackground: String = "#1E1E20",
    val keyFace: String = "#636366",
    val keyLabel: String = "#FFFFFF",
    val accentBlue: String = "#0A84FF",
    val panelHighlight: String = "#FFFFFF",
    val returnKey: String = "#F2F2F7",
    val suggestionBar: String = "#1E1E20",
    // ─── اختيارية ───
    val keyBackgroundPressed: String? = null,
    val modifierKey: String? = null,
    val textSecondary: String? = null,
    val suggestionText: String? = null,
    val bottomIcon: String? = null,
    val returnKeyText: String? = null,
    val separator: String? = null
)

/** Images for an image-based theme (cat, bear, anime…). Null for colour-only themes. */
data class BMKThemeImages(
    val keyFaceUrl: String? = null,
    val backgroundUrl: String? = null
)

/** One installable theme, as stored on the BMCodz store. */
data class BMKTheme(
    val id: String,
    val name: String,
    val author: String = "BMCodz",
    val type: String = "color",          // "color" or "image"
    val version: String = "1.0.0",
    val sizeKb: Int = 0,
    val license: String = "CC0-1.0",
    val tags: List<String> = emptyList(),
    val previewUrl: String? = null,
    val description: String = "",
    val colors: BMKThemeColors = BMKThemeColors(),
    val images: BMKThemeImages? = null,
    // Local paths filled in after download:
    val localPreviewPath: String? = null,
    val localKeyFacePath: String? = null,
    val localBackgroundPath: String? = null
)

/** The manifest file at the root of the store repository. */
data class BMKManifest(
    val name: String = "BM Keyboard Official Store",
    val author: String = "BMCodz",
    val version: String = "1.0.0",
    val baseUrl: String = "",
    val themes: List<String> = emptyList(),
    val fonts: List<String> = emptyList(),
    val sounds: List<String> = emptyList(),
    val stickers: List<String> = emptyList(),
    /** Shortcut packs: the manifest's "shortcuts" array (v7.76). */
    val shortcuts: List<String> = emptyList()
)

fun BMKTheme.toThemeColors(base: ThemeColors): ThemeColors {
    val c = colors
    fun hex(s: String?, fallback: Int): Int =
        s?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() } ?: fallback

    val keyLabelColor = hex(c.keyLabel, base.textPrimary)
    // لون النص الثانوي: لو الثيم وفره خده، وإلا نشتقه من keyLabel بشفافية 60%
    val textSecondaryColor = c.textSecondary?.let { hex(it, base.textSecondary) }
        ?: withAlpha(keyLabelColor, 0.6f)
    // لون أيقونات البار السفلي: لو الثيم وفره خده، وإلا نستخدم textSecondary
    val bottomIconColor = c.bottomIcon?.let { hex(it, base.bottomIcon) }
        ?: textSecondaryColor

    return base.copy(
        keyboardBackground = hex(c.keyboardBackground, base.keyboardBackground),
        keyBackground = hex(c.keyFace, base.keyBackground),
        keyBackgroundPressed = hex(c.keyBackgroundPressed, base.keyBackgroundPressed),
        modifierKeyBackground = hex(c.modifierKey, hex(c.keyFace, base.modifierKeyBackground)),
        modifierKeyBackgroundPressed = hex(c.keyBackgroundPressed, base.modifierKeyBackgroundPressed),
        textPrimary = keyLabelColor,
        textSecondary = textSecondaryColor,
        accentBlue = hex(c.accentBlue, base.accentBlue),
        returnKeyBlue = hex(c.returnKey, base.returnKeyBlue),
        returnKeyText = hex(c.returnKeyText, base.returnKeyText),
        suggestionStripBackground = hex(c.suggestionBar, base.suggestionStripBackground),
        suggestionStripText = hex(c.suggestionText, textSecondaryColor),
        bottomIcon = bottomIconColor,
        panelHighlight = hex(c.panelHighlight, base.panelHighlight),
        separator = hex(c.separator, textSecondaryColor)
    )
}

private fun withAlpha(color: Int, alpha: Float): Int =
    (color and 0x00FFFFFF) or ((alpha * 255).toInt() shl 24)