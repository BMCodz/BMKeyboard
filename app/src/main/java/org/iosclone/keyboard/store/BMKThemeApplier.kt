/*
 * BMKeyboard - BMK Theme Store
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */

package org.iosclone.keyboard.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import org.iosclone.keyboard.settings.KeyboardPreferences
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
        return installed.id
    }

    private fun bmkParseColor(hex: String): Int =
        runCatching { Color.parseColor(hex) }.getOrDefault(Color.TRANSPARENT)
}