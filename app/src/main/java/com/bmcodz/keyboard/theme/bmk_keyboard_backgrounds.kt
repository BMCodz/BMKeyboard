/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/**
 * Your own pictures behind the keys (Settings › Background Picture), one for portrait and
 * an optional one for landscape (none = the portrait one). Stored scaled down in the app.
 */
object KeyboardBackgrounds {
    private const val MAX_SIDE = 1600

    private fun dir(context: Context) = File(context.filesDir, "backgrounds")
    fun file(context: Context, landscape: Boolean) = File(dir(context), if (landscape) "landscape.jpg" else "portrait.jpg")
    fun has(context: Context, landscape: Boolean) = file(context, landscape).isFile

    @Volatile private var cache: Triple<String, Long, Bitmap>? = null

    /**
     * Longest side a background picture is decoded at. It is drawn behind the keys, never
     * bigger than the screen, so anything above this is thrown away: decoding a 50 MP photo
     * whole costs about 190 MB, on the main thread, every time the keyboard opens.
     */
    private const val MAX_DECODE_SIDE = 2048

    /** Decodes [f] at most [MAX_DECODE_SIDE] px on its long side (bounds first, then inSampleSize). */
    private fun decodeSampled(f: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_DECODE_SIDE) sample *= 2
        return try {
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (_: Throwable) { null }
    }

    /** The picture to draw for this orientation (landscape falls back to portrait), or null. */
    fun bitmap(context: Context, landscape: Boolean): Bitmap? {
        val f = file(context, landscape).takeIf { it.isFile } ?: file(context, false).takeIf { it.isFile } ?: return null
        cache?.let { (path, stamp, bmp) -> if (path == f.path && stamp == f.lastModified()) return bmp }
        val bmp = decodeSampled(f) ?: return null
        cache = Triple(f.path, f.lastModified(), bmp)
        return bmp
    }

    private var anyCache: Triple<String, Long, Bitmap>? = null

    /**
     * Any picture by path (a custom background), decoded once per file version and shared with
     * the keyboard: when the keyboard has already decoded this file, Settings reuses the bitmap
     * instead of decoding a 12-50 MP photo on the frame it is drawing.
     */
    fun bitmapAt(path: String): Bitmap? {
        val f = File(path).takeIf { it.isFile } ?: return null
        anyCache?.let { (cached, stamp, bmp) -> if (cached == f.path && stamp == f.lastModified()) return bmp }
        val bmp = decodeSampled(f) ?: return null
        anyCache = Triple(f.path, f.lastModified(), bmp)
        return bmp
    }

    /** Saves the picture at [uri] (scaled to at most 1600 px). False when it isn't a picture. */
    fun save(context: Context, uri: Uri, landscape: Boolean): Boolean = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) false else {
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
            if (bmp == null) false else {
                val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(bmp.width, bmp.height))
                val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true) else bmp
                dir(context).mkdirs()
                file(context, landscape).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                cache = null
                true
            }
        }
    } catch (_: Throwable) { false }

    fun remove(context: Context, landscape: Boolean) { file(context, landscape).delete(); cache = null }

    /**
     * Saves a picture picked in Settings as the keyboard's own background, scaled down once
     * here so the keyboard never has to decode a camera photo. Returns the file's path, or
     * null when it isn't a picture.
     */
    fun saveCustom(context: Context, uri: Uri): String? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_DECODE_SIDE) sample *= 2
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
            if (bmp == null) null else {
                val scale = minOf(1f, MAX_DECODE_SIDE.toFloat() / maxOf(bmp.width, bmp.height))
                val out = if (scale < 1f)
                    Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
                else bmp
                // One file, one name: an earlier picture with another extension would otherwise
                // stay on disk forever, with nothing pointing at it any more.
                context.filesDir.listFiles()?.forEach { if (it.name.startsWith("custom_bg.") && it.name != "custom_bg.jpg") it.delete() }
                val dest = File(context.filesDir, "custom_bg.jpg")
                dest.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                anyCache = null
                dest.absolutePath
            }
        }
    } catch (_: Throwable) { null }

    /** Drops the decoded-picture cache (after resets, restores or manual file changes). */
    fun clearCache() { cache = null }
}
