/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.sp

/**
 * Remote preview thumbnail with a neutral placeholder while it loads. The
 * download is capped and origin-checked by BMKStoreHttp, like every other store
 * fetch. [onClick] makes the thumbnail itself a button (the sound preview tap).
 */
@Composable
fun BMKStorePreview(
    url: String?,
    dark: Boolean,
    modifier: Modifier = Modifier,
    /** Longest edge the picture is decoded at: it is a thumbnail, not the original file (v7.15). */
    maxPx: Int = 320,
    onClick: (() -> Unit)? = null,
) {
    var bitmap by remember(url, maxPx) { mutableStateOf(BMKStoreImages.cached(url, maxPx)) }
    LaunchedEffect(url, maxPx) {
        if (url == null) return@LaunchedEffect
        BMKStoreImages.load(url, maxPx)?.let { bitmap = it }
    }
    val box = if (onClick != null) modifier.clickable { onClick() } else modifier
    Box(
        box.background(if (dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text("·", color = if (dark) Color(0xFF8E8E93) else Color(0xFF6C6C70), fontSize = 16.sp)
        }
    }
}


