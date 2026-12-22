/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import android.content.Context
import com.bmcodz.keyboard.audio.BMKSoundPacks
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Store tap-sound packs.
 *
 * An installed pack lives where BMKSoundPacks says: filesDir/bmkSounds/<id>/ with
 * tap/space/enter/delete/shift and a pack.json marker. The marker is written last
 * and inside a staging folder that is renamed into place, so a failed download
 * never leaves half a pack that AudioHapticFeedback could load.
 *
 * Only the individual files in the descriptor's "files" map are downloaded; the
 * pack's .zip archive is ignored, because the player wants files it can hand to
 * SoundPool by path.
 */
object BMKSoundRepository {

    private const val MIN_SOUND_BYTES = 256

    /** Every entry in manifest.sounds; broken or unsafe entries are skipped. */
    fun bmkFetchSoundPacks(
        manifest: BMKManifest,
        fetchText: (String) -> String = { url -> BMKStoreHttp.text(url) },
    ): Result<List<BMKSoundPack>> = runCatching {
        val out = ArrayList<BMKSoundPack>()
        for (path in manifest.sounds) {
            if (out.size >= BMKStoreGuard.MAX_ENTRIES) break
            val url = BMKStoreGuard.assetUrl(manifest.baseUrl, path) ?: continue
            val pack = runCatching {
                BMKSoundPack.fromJson(JSONObject(fetchText(url)), manifest.baseUrl)
            }.getOrNull()
            if (pack != null) out.add(pack)
        }
        out
    }

    /** Ids of packs that finished installing. */
    fun bmkInstalledSoundIds(context: Context): Set<String> = BMKSoundPacks.bmkInstalledIds(context)

    /** Downloads the pack's sounds into a staging folder, then swaps it in. Writes no preference. */
    fun bmkInstallSound(context: Context, pack: BMKSoundPack): Result<Unit> = runCatching {
        if (!BMKStoreGuard.isValidId(pack.id)) throw IOException("refusing unsafe sound pack id")
        val root = File(context.filesDir, BMKSoundPacks.ROOT).apply { mkdirs() }
        val staging = BMKStoreGuard.childOf(root, ".tmp-" + pack.id)
        if (staging.exists() && !staging.deleteRecursively()) throw IOException("cannot clear the staging folder")
        if (!staging.mkdirs()) throw IOException("cannot create the staging folder")
        try {
            for ((slot, url) in pack.files) {
                if (slot !in BMKSoundPacks.SLOTS) continue
                val body = BMKStoreHttp.bytes(url, BMKStoreGuard.MAX_SOUND_BYTES)
                if (body.size < MIN_SOUND_BYTES || !BMKStoreGuard.looksLikeAudio(body)) {
                    throw IOException(slot + " is not a usable audio file")
                }
                val ext = if (url.endsWith(".mp3", ignoreCase = true)) "mp3" else "ogg"
                BMKStoreHttp.writeTo(BMKStoreGuard.childOf(staging, slot + "." + ext), body)
            }
            val marker = JSONObject()
                .put("id", pack.id)
                .put("name", pack.name)
                .put("author", pack.author)
                .put("version", pack.version)
                .put("license", pack.license)
            BMKStoreHttp.writeTo(
                BMKStoreGuard.childOf(staging, BMKSoundPacks.MARKER),
                marker.toString().toByteArray(Charsets.UTF_8)
            )
            val target = BMKSoundPacks.bmkDir(context, pack.id)
                ?: throw IOException("refusing unsafe sound pack id")
            if (target.exists() && !target.deleteRecursively()) throw IOException("cannot replace the installed pack")
            if (!staging.renameTo(target)) throw IOException("cannot move the pack into place")
        } catch (t: Throwable) {
            staging.deleteRecursively()
            throw t
        }
        Unit
    }

    /** Deletes the installed pack. The caller resets prefs.soundPack if it was active. */
    fun bmkUninstallSound(context: Context, id: String): Result<Unit> = runCatching {
        val dir = BMKSoundPacks.bmkDir(context, id) ?: throw IOException("refusing unsafe sound pack id")
        if (!dir.exists()) throw IOException("that pack is not installed")
        if (!dir.deleteRecursively()) throw IOException("cannot delete the pack folder")
        Unit
    }
}
