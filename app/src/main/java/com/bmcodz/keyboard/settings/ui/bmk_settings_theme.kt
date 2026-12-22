/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BMKGreen = Color(0xFF34C759)
/**
 * The app's accent: graphite, not blue (Liquid Glass look: neutral greys and glass).
 * Kept under the old names so every screen follows: near-black in light mode, soft
 * white in dark mode.
 */
val BMKBlue = Color(0xFF1C1C1E)
val BMKBlueDark = Color(0xFFF2F2F7)

/** Accent for the current mode (text buttons, checkmarks, selection rings, sliders). */
fun glassAccent(dark: Boolean): Color = if (dark) BMKBlueDark else BMKBlue

/** Liquid Glass surfaces: frosted card fill, its bright top edge, and the capsule button fill. */
fun glassCard(dark: Boolean): Color = if (dark) Color(0xB81C1C1E) else Color(0xC7FFFFFF)
fun glassEdge(dark: Boolean): Color = if (dark) Color(0x1FFFFFFF) else Color(0xE6FFFFFF)
fun glassCapsule(dark: Boolean): Color = if (dark) Color(0x3D787880) else Color(0x1F787880)

val BMKLightBackground = Color(0xFFF2F2F7)
val BMKLightCardBackground = Color(0xFFFFFFFF)
val BMKLightSeparator = Color(0xFFC6C6C8)
val BMKLightText = Color(0xFF000000)
val BMKLightTextSecondary = Color(0xFF8E8E93)

val BMKDarkBackground = Color(0xFF000000)
val BMKDarkCardBackground = Color(0xFF1C1C1E)
val BMKDarkSeparator = Color(0xFF38383A)
val BMKDarkText = Color(0xFFFFFFFF)
val BMKDarkTextSecondary = Color(0xFF8E8E93)

private val LightColorScheme = lightColorScheme(
    primary = BMKBlue,
    background = BMKLightBackground,
    surface = BMKLightCardBackground,
    onPrimary = Color.White,
    onBackground = BMKLightText,
    onSurface = BMKLightText
)

private val DarkColorScheme = darkColorScheme(
    primary = BMKBlueDark,
    background = BMKDarkBackground,
    surface = BMKDarkCardBackground,
    onPrimary = Color.White,
    onBackground = BMKDarkText,
    onSurface = BMKDarkText
)

@Composable
fun BMKSettingsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    // Direction comes from the app language, not only from the phone: choosing Arabic inside
    // Settings mirrors every screen under this theme at once, and choosing English mirrors it
    // back without a restart. Reading the version is what makes the switch recompose.
    val version = com.bmcodz.keyboard.i18n.I18n.languageVersion.value
    val rtl = androidx.compose.runtime.remember(version) { com.bmcodz.keyboard.i18n.I18n.isRtl }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (rtl) androidx.compose.ui.unit.LayoutDirection.Rtl
            else androidx.compose.ui.unit.LayoutDirection.Ltr
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
