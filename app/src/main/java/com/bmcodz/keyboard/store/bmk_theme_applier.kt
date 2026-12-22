/*
 * BMKeyboard - BMK Theme Store
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.bmcodz.keyboard.settings.KeyboardPreferences
import java.io.File

/**
 * Converts a downloaded [BMKTheme] into the app's own colour/image format.
 *
 * @author BMCodz
 */
object BMKThemeApplier {

    /** The app's known colour keys → ARGB int. */
    fun bmkColorsOf(theme: BMKTheme): Map<String, Int> = mapOf(
        "keyboardBackground" to bmkParseColor(theme.colors.keyboardBackground),
        "keyFace" to bmkParseColor(theme.colors.keyFace),
        "keyLabel" to bmkParseColor(theme.colors.keyLabel),
        "accentBlue" to bmkParseColor(theme.colors.accentBlue),
        "panelHighlight" to bmkParseColor(theme.colors.panelHighlight),
        "returnKey" to bmkParseColor(theme.colors.returnKey),
        "suggestionBar" to bmkParseColor(theme.colors.suggestionBar)
    )

    // Decoded once per file version. The keyboard asks for these on every theme apply, i.e.
    // after every settings change, so decoding again each time is pure main-thread cost.
    private var keyFaceCache: Triple<String, Long, Bitmap>? = null
    private var backgroundCache: Triple<String, Long, Bitmap>? = null

    /** Local key-face bitmap for image themes, or null. */
    fun bmkKeyFaceBitmap(theme: BMKTheme): Bitmap? {
        val f = theme.localKeyFacePath?.let(::File)?.takeIf { it.isFile } ?: return null
        keyFaceCache?.let { (path, stamp, bmp) -> if (path == f.path && stamp == f.lastModified()) return bmp }
        val bmp = runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() ?: return null
        keyFaceCache = Triple(f.path, f.lastModified(), bmp)
        return bmp
    }

    /** Local background bitmap for image themes, or null. */
    fun bmkBackgroundBitmap(theme: BMKTheme): Bitmap? {
        val f = theme.localBackgroundPath?.let(::File)?.takeIf { it.isFile } ?: return null
        backgroundCache?.let { (path, stamp, bmp) -> if (path == f.path && stamp == f.lastModified()) return bmp }
        val bmp = runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() ?: return null
        backgroundCache = Triple(f.path, f.lastModified(), bmp)
        return bmp
    }

    /**
     * Applies [themeId] to the live keyboard by writing it to [prefs].activeStoreThemeId.
     *
     * - Blank [themeId]: clears the active store theme (back to the built-in theme).
     * - Otherwise: verifies the theme is actually installed via
     *   [BMKThemeRepository.bmkFindInstalled]; if it isn't, the pref is left untouched.
     *
     * Returning the id that ended up active (or "" when cleared) lets callers update their
     * UI without re-reading prefs.
     */
    fun bmkApplyToKeyboard(
        context: Context,
        prefs: KeyboardPreferences,
        themeId: String
    ): String {
        if (themeId.isBlank()) {
            prefs.activeStoreThemeId = ""
            return ""
        }
        val installed = BMKThemeRepository.bmkFindInstalled(context, themeId)
            ?: return prefs.activeStoreThemeId   // not installed — keep whatever was active
        prefs.activeStoreThemeId = installed.id
        // The keyboard only reads the store theme while the theme mode is STORE, so applying one
        // without this line left the keyboard on its old look and the Apply button looked dead
        // (v7.68). Applying is what switches the mode.
        prefs.themeMode = com.bmcodz.keyboard.theme.ThemeMode.STORE
        // Custom Look and the colour editor are the user's own overrides, layered on top of a
        // theme's colours. Left on, they re-tint a published theme into something it was not
        // published as (v7.72), so applying a theme turns them off. Per-key customisations stay:
        // those are his content, not a look.
        val store = com.bmcodz.keyboard.theme.AppearanceStore(context)
        val cfg = store.load()
        if (cfg.customEnabled || cfg.colorsLight.isNotEmpty() || cfg.colorsDark.isNotEmpty() ||
            cfg.preset != com.bmcodz.keyboard.theme.ThemePreset.STOCK
        ) {
            store.save(
                cfg.copy(
                    customEnabled = false,
                    colorsLight = emptyMap(),
                    colorsDark = emptyMap(),
                    // A theme decides the whole look, so no preset is left selected behind it.
                    preset = com.bmcodz.keyboard.theme.ThemePreset.STOCK,
                )
            )
        }
        return installed.id
    }

    private fun bmkParseColor(hex: String): Int =
        runCatching { Color.parseColor(hex) }.getOrDefault(Color.TRANSPARENT)
}