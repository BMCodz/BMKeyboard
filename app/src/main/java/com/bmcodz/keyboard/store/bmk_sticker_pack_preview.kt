/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaPlayer
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.util.zip.ZipInputStream

/** One sticker of a pack, unpacked in the cache: the picture and, when it has one, its sound. */
data class BMKPreviewSticker(val image: File, val sound: File?)

/**
 * A pack's own stickers, fetched for the store's preview (v7.96).
 *
 * The store used to show `preview.png` — one still picture of the pack. This downloads the pack
 * file once, unpacks it into `cacheDir/store-preview/<id>/` and hands back every sticker with its
 * sound, so the sheet can play the pack instead of describing it. A pack already unpacked is
 * reused; the cache is keyed by the pack id and its published size, so a new version re-downloads
 * and an unchanged one costs nothing.
 */
object BMKStickerPackPreviewFiles {

    private const val MAX_BYTES = 24L * 1024 * 1024
    private val IMAGE_EXTENSIONS = setOf("webp", "png", "gif")
    private val SOUND_EXTENSIONS = setOf("opus", "m4a", "ogg", "mp3")

    /** Blocking; call off the main thread. Returns an empty list when the pack cannot be read. */
    fun load(context: Context, pack: BMKStickerPack): List<BMKPreviewSticker> {
        val dir = File(File(context.cacheDir, "store-preview"), pack.id.replace(Regex("[^A-Za-z0-9._-]"), "_"))
        val marker = File(dir, ".done-${pack.sizeKb}")
        if (marker.isFile) return read(dir)

        runCatching {
            dir.deleteRecursively()
            dir.mkdirs()
            val tmp = File(dir, "pack.zip")
            val conn = (java.net.URL(pack.fileUrl).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_BYTES) break
                        out.write(buffer, 0, read)
                    }
                }
            }
            unpack(tmp, dir)
            tmp.delete()
            marker.createNewFile()
        }
        return read(dir)
    }

    private fun unpack(zip: File, dir: File) {
        ZipInputStream(zip.inputStream().buffered()).use { stream ->
            while (true) {
                val entry = stream.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name.substringAfterLast('/').substringAfterLast('\\')
                if (name.isBlank() || name.contains("..")) continue
                val extension = name.substringAfterLast('.', "").lowercase()
                if (extension !in IMAGE_EXTENSIONS && extension !in SOUND_EXTENSIONS) continue
                val target = File(dir, name)
                runCatching { target.outputStream().use { out -> stream.copyTo(out) } }
            }
        }
    }

    private fun read(dir: File): List<BMKPreviewSticker> {
        val files = dir.listFiles()?.filter { it.isFile } ?: return emptyList()
        val sounds = files.filter { it.extension.lowercase() in SOUND_EXTENSIONS }
            .associateBy { it.nameWithoutExtension.lowercase() }
        return files
            .filter { it.extension.lowercase() in IMAGE_EXTENSIONS && it.nameWithoutExtension.lowercase() != "tray" }
            .sortedBy { it.name }
            .map { image ->
                BMKPreviewSticker(
                    image = image,
                    sound = sounds[image.nameWithoutExtension.lowercase()],
                )
            }
    }
}

/**
 * The pack's stickers as a grid that moves: an animated WebP plays, and tapping a sticker plays
 * that sticker's sound, one at a time. A sticker with no sound is simply silent.
 */
@Composable
fun BMKStickerPackPreviewGrid(
    stickers: List<BMKPreviewSticker>,
    modifier: Modifier = Modifier,
) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }

    fun play(sound: File) {
        runCatching { player?.release() }
        player = null
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(sound.path)
                setOnCompletionListener { finished ->
                    runCatching { finished.release() }
                    if (player === finished) player = null
                }
                prepare()
                start()
            }
        }.onFailure {
            runCatching { player?.release() }
            player = null
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = modifier,
    ) {
        items(stickers) { sticker ->
            Box(
                Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = sticker.sound != null) {
                        sticker.sound?.let { play(it) }
                    }
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
                    },
                    update = { view -> view.setImageDrawable(stickerDrawable(sticker.image)) },
                )
            }
        }
    }
}

/** An animated WebP as a moving drawable where the platform can, a still one everywhere else. */
private fun stickerDrawable(file: File): Drawable? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)).also { drawable ->
            (drawable as? AnimatedImageDrawable)?.start()
        }
    } else {
        BitmapFactory.decodeFile(file.path)?.let { BitmapDrawable(null, it) }
    }
}.getOrNull()
