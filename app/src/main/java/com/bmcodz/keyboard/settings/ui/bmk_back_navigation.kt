/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/**
 * The phone's Back button, inside Settings (v7.14).
 *
 * One rule, everywhere: Back closes the topmost thing that is open and nothing else. A sheet or
 * an alert closes; a subpage goes back to the page under it; on the home page with nothing open,
 * Back leaves Settings the way it always did. Nothing here swallows a press without acting on it,
 * and nothing here closes the activity out from under a sheet.
 *
 * This helper is what every sheet and dialog calls, so each one closes itself without the page
 * having to know it is open. Compose sends Back to the handler that was composed last, which is
 * the one belonging to the sheet drawn on top, so the order is the order on screen.
 *
 * A mandatory update notice is the one deliberate exception: it has no way out, so it keeps the
 * Back press instead of closing (see UpdateNoticeSheet).
 */
@Composable
internal fun BMKBackClosesOverlay(onClose: () -> Unit) {
    BackHandler(enabled = true) { onClose() }
}
