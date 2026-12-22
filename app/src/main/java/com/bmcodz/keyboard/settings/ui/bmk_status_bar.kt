/*
 * BMKeyboard - the status bar, for every Settings page
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import android.app.Activity
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Keeps the status bar transparent on a Settings page, so it takes the colour of the page behind
 * it - white on a light page, black on a dark one - and flips its icons to stay readable there.
 *
 * Called by every top-level page rather than from one place, because the icons have to follow the
 * page's own light/dark state: a page that never called it would keep whatever the last page set.
 *
 * Nothing here restores an old colour on the way out. The Settings window belongs to these pages,
 * and putting a stale colour back is what left a strip of the wrong shade behind after the store
 * closed.
 */
@Composable
fun BMKStatusBar(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // A transparent bar must not be given a scrim of its own: that scrim is what makes it
            // read as grey instead of the page colour.
            window.isStatusBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
    }
}
