package org.iosclone.keyboard.theme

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

    /** The picture to draw for this orientation (landscape falls back to portrait), or null. */
    fun bitmap(context: Context, landscape: Boolean): Bitmap? {
        val f = file(context, landscape).takeIf { it.isFile } ?: file(context, false).takeIf { it.isFile } ?: return null
        cache?.let { (path, stamp, bmp) -> if (path == f.path && stamp == f.lastModified()) return bmp }
        val bmp = try { BitmapFactory.decodeFile(f.path) } catch (_: Throwable) { null } ?: return null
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
        val bmp = try { BitmapFactory.decodeFile(f.path) } catch (_: Throwable) { null } ?: return null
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

    /** Drops the decoded-picture cache (after resets, restores or manual file changes). */
    fun clearCache() { cache = null }
}
