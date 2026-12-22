/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream

/**
 * One file on its way out: either a prepared copy in the cache ([file]) or the original the picker
 * handed us ([uri]). [size] is what the request will actually carry, or -1 when the phone cannot
 * tell us before reading it.
 */
internal class FeedbackUpload(
    val file: File?,
    val uri: Uri?,
    val name: String,
    val mime: String,
    val size: Long,
)

/** The long edge a photo is cut down to. Enough to read a bug, a tenth of the bytes. */
private const val MAX_EDGE = 1600

/** Anything under this and under [MAX_EDGE] goes out untouched, so a screenshot stays crisp. */
private const val SMALL_ENOUGH = 900_000L

private const val JPEG_QUALITY = 85

/**
 * Turns what was picked into what is actually uploaded (v7.30).
 *
 * A phone photo is 3–8 MB, and the sheet used to send those bytes exactly as the camera wrote
 * them: minutes on mobile data for a picture whose point is "this row is cut off". Every image is
 * now decoded, cut to [MAX_EDGE] on its long edge, turned upright from its EXIF rotation and
 * re-encoded as JPEG at [JPEG_QUALITY], which lands around 200–500 KB. A picture that is already
 * small enough is left alone.
 *
 * Videos and everything else are not touched: they are streamed straight from the provider, so
 * their bytes never sit in memory.
 */
internal fun prepareUploads(context: Context, files: List<FeedbackFile>): List<FeedbackUpload> =
    files.map { file ->
        if (file.mime.startsWith("image/")) prepareImage(context, file)
        else FeedbackUpload(null, file.uri, file.name, file.mime, sizeOf(context, file.uri))
    }

/** The bytes a provider reports for a uri, or -1 when it does not say. */
internal fun sizeOf(context: Context, uri: Uri): Long = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) cursor.getLong(index) else -1L
    } ?: -1L
}.getOrDefault(-1L)

private fun prepareImage(context: Context, file: FeedbackFile): FeedbackUpload {
    val original = sizeOf(context, file.uri)
    val prepared = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(file.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return@runCatching null

        val longEdge = maxOf(width, height)
        if (longEdge <= MAX_EDGE && original in 1..SMALL_ENOUGH) return@runCatching null

        // Decode at most twice the target, then scale the rest of the way: a 12 MP photo decoded
        // whole is 48 MB of pixels for nothing.
        var sample = 1
        while (longEdge / (sample * 2) >= MAX_EDGE) sample *= 2
        val decoded = context.contentResolver.openInputStream(file.uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@runCatching null

        val scaled = scaleDown(decoded, MAX_EDGE)
        val upright = turnedUpright(scaled, orientationOf(context, file.uri))
        val out = File(
            File(context.cacheDir, "feedback"),
            file.name.substringBeforeLast('.').ifBlank { "photo" } + ".jpg",
        )
        out.parentFile?.mkdirs()
        FileOutputStream(out).use { upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }

        // Each bitmap is recycled exactly once, whichever steps returned the same object.
        if (upright !== scaled) upright.recycle()
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()

        if (out.length() <= 0L) null
        else FeedbackUpload(out, null, out.name, "image/jpeg", out.length())
    }.getOrNull()
    // Anything that goes wrong on the way (an odd format, no memory) falls back to the original
    // bytes: a slow report is better than no report.
    return prepared ?: FeedbackUpload(null, file.uri, file.name, file.mime, original)
}

private fun scaleDown(bitmap: Bitmap, maxEdge: Int): Bitmap {
    val longEdge = maxOf(bitmap.width, bitmap.height)
    if (longEdge <= maxEdge) return bitmap
    val ratio = maxEdge.toFloat() / longEdge
    val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
    val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, width, height, true)
}

/**
 * Re-encoding drops EXIF, so the rotation the camera wrote has to be applied to the pixels or a
 * photo taken sideways arrives sideways.
 */
private fun turnedUpright(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        2 -> matrix.setScale(-1f, 1f)
        3 -> matrix.setRotate(180f)
        4 -> matrix.setScale(1f, -1f)
        5 -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        6 -> matrix.setRotate(90f)
        7 -> {
            matrix.setRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        8 -> matrix.setRotate(270f)
        else -> return bitmap
    }
    return runCatching {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }.getOrDefault(bitmap)
}

/**
 * The rotation the camera wrote into the file. The platform class is deprecated but it is the one
 * that ships with Android, so nothing new has to be added to the build for it.
 */
@Suppress("DEPRECATION")
private fun orientationOf(context: Context, uri: Uri): Int {
    if (Build.VERSION.SDK_INT < 24) return 1
    return runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            android.media.ExifInterface(stream).getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: 1
    }.getOrDefault(1)
}

/** A byte count the way a person reads one: "1.4 MB", "320 KB", "12 B". */
internal fun readableSize(bytes: Long): String = when {
    bytes >= 1_000_000L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> String.format(java.util.Locale.US, "%d KB", bytes / 1_000L)
    else -> "$bytes B"
}
