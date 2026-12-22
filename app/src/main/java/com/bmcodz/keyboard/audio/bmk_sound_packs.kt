/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.audio

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Where a sound pack downloaded from the Store lives, and which file plays for
 * each kind of key. The layout is owned here so the store installer and the
 * player cannot drift apart.
 *
 *   filesDir/bmkSounds/<id>/tap.ogg     (or .mp3)
 *   filesDir/bmkSounds/<id>/space.ogg
 *   filesDir/bmkSounds/<id>/enter.ogg
 *   filesDir/bmkSounds/<id>/delete.ogg
 *   filesDir/bmkSounds/<id>/shift.ogg
 *   filesDir/bmkSounds/<id>/pack.json   written last, so a half-downloaded pack
 *                                       never counts as installed
 *
 * Ids come from the manifest, so every one is checked before it becomes a folder
 * name. The built-in packs in res/raw are untouched: they keep their own ids.
 */
object BMKSoundPacks {

    const val ROOT = "bmkSounds"
    const val MARKER = "pack.json"
    val SLOTS = listOf("tap", "space", "enter", "delete", "shift")
    private val ID_RE = Regex("^[a-z0-9][a-z0-9_-]{0,63}$")

    /** The pack's folder, or null for an id that is not a plain file-name token. */
    fun bmkDir(context: Context, id: String): File? =
        if (!ID_RE.matches(id)) null else File(File(context.filesDir, ROOT), id)

    /** One slot's file, .ogg first then .mp3; null when the pack does not carry it. */
    fun bmkFile(context: Context, id: String, slot: String): File? {
        val dir = bmkDir(context, id) ?: return null
        if (slot !in SLOTS) return null
        for (ext in arrayOf("ogg", "mp3")) {
            val f = File(dir, slot + "." + ext)
            if (f.isFile && f.length() > 0L) return f
        }
        return null
    }

    /**
     * The three files AudioHapticFeedback loads, in its own order:
     * tap, delete, then one file for the space bar and the return key
     * (space.ogg, else enter.ogg, else tap). Null when the pack is not installed.
     *
     * The app plays one sound for both the space bar and return
     * (SoundType.RETURN_SPACE), so a pack's enter.ogg is kept on disk but only
     * used as the fallback here.
     */
    fun bmkSlots(context: Context, id: String): Array<File>? {
        val tap = bmkFile(context, id, "tap") ?: return null
        val delete = bmkFile(context, id, "delete") ?: tap
        val space = bmkFile(context, id, "space") ?: bmkFile(context, id, "enter") ?: tap
        return arrayOf(tap, delete, space)
    }

    /** Ids of packs that finished installing. */
    fun bmkInstalledIds(context: Context): Set<String> {
        val dirs = File(context.filesDir, ROOT).listFiles() ?: return emptySet()
        return dirs.asSequence()
            .filter { it.isDirectory && ID_RE.matches(it.name) && File(it, MARKER).isFile }
            .map { it.name }
            .toSet()
    }

    /** The pack's own title from its marker, for the Settings row; null when not installed. */
    fun bmkDisplayName(context: Context, id: String): String? {
        val dir = bmkDir(context, id) ?: return null
        val marker = File(dir, MARKER)
        if (!marker.isFile) return null
        return runCatching { JSONObject(marker.readText()).optString("name") }.getOrNull()?.takeIf { it.isNotBlank() }
    }
}
