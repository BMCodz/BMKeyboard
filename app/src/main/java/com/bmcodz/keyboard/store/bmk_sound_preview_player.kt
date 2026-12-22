/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.bmcodz.keyboard.audio.BMKSoundPacks
import java.io.File
import java.io.IOException

/**
 * Plays a real sample of a store sound pack: the pack's own tap sound, which is
 * the file Get installs and Use plays on every key.
 *
 * Installed pack: the file on disk. Not installed yet: the pack's tap file is
 * downloaded once into the app cache (a few KB) through the same pinned,
 * size-capped download the installer uses, so Play is honest before Get and
 * costs nothing the second time. Nothing is fetched until Play is tapped.
 *
 * The previous path went through AudioHapticFeedback, which can only load the
 * built-in res/raw packs or an already installed folder. A store pack that was
 * not installed yet therefore had no samples to load and every preview played
 * the built-in click; only "typewriter", which also exists as a built-in pack,
 * sounded like itself.
 */
internal class BMKSoundPreviewPlayer(private val context: Context) {

    private var player: MediaPlayer? = null

    fun bmkRelease() {
        val p = player ?: return
        player = null
        runCatching { p.release() }
    }

    /**
     * Plays [pack]'s tap sound at [volumePercent]. [onError] gets a short message
     * when there is nothing to play (no connection and no sample cached yet).
     */
    suspend fun bmkPlay(pack: BMKSoundPack, volumePercent: Int, onError: (String) -> Unit = {}) {
        bmkRelease()
        val volume = volumePercent.coerceIn(1, 100) / 100f
        val file = withContext(Dispatchers.IO) {
            BMKSoundPacks.bmkFile(context, pack.id, "tap") ?: bmkSample(pack)
        }
        if (file == null) {
            onError("Couldn't load this pack's sample")
            return
        }
        val ready = withContext(Dispatchers.IO) {
            runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(file.absolutePath)
                    prepare()
                }
            }.getOrNull()
        }
        if (ready == null) {
            onError("Couldn't play this pack's sample")
            return
        }
        player = ready
        ready.setVolume(volume, volume)
        ready.setOnCompletionListener { mp ->
            if (player === mp) player = null
            runCatching { mp.release() }
        }
        runCatching { ready.start() }.onFailure {
            if (player === ready) player = null
            runCatching { ready.release() }
            onError("Couldn't play this pack's sample")
        }
    }

    /** The pack's tap file in the app cache, downloaded on the first Play only. */
    private fun bmkSample(pack: BMKSoundPack): File? {
        val url = pack.files["tap"] ?: return null
        val ext = if (url.endsWith(".mp3", ignoreCase = true)) "mp3" else "ogg"
        val dir = File(context.cacheDir, "bmkSoundPreviews").apply { mkdirs() }
        val out = File(dir, pack.id + "." + ext)
        if (out.isFile && out.length() > 0L) return out
        return try {
            val body = BMKStoreHttp.bytes(url, BMKStoreGuard.MAX_SOUND_BYTES)
            if (body.size < 256 || !BMKStoreGuard.looksLikeAudio(body)) return null
            val tmp = File(dir, pack.id + ".part")
            tmp.writeBytes(body)
            if (tmp.renameTo(out)) out else { tmp.delete(); null }
        } catch (e: IOException) {
            null
        }
    }
}
