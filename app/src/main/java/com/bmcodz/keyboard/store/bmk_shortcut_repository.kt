/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import android.content.Context
import com.bmcodz.keyboard.dictionary.ShortcutFile
import com.bmcodz.keyboard.dictionary.TextReplacementManager
import org.json.JSONObject

/**
 * Shortcut packs: the descriptors in the manifest, and importing one into the user's own
 * shortcuts.
 *
 * Import is a merge, not an install: `TextReplacementManager.importPairs` already knows how to
 * add a shortcut, update one whose phrase changed, and leave the rest alone, and it is the same
 * call the Text Replacement page makes when a file is picked from the phone (v7.76). Nothing is
 * ever deleted by an import.
 */
object BMKShortcutRepository {

    /** A shortcuts file is small; the container caps itself at 4 MB, so this is generous. */
    private const val MAX_BYTES = 2_000_000L

    /** Which packs were imported, and the version that was imported, in the store's own prefs. */
    private const val PREFS = "bmk_store_shortcuts"

    fun bmkFetchShortcutPacks(
        manifest: BMKManifest,
        fetchText: (String) -> String,
    ): Result<List<BMKShortcutPack>> = runCatching {
        val out = ArrayList<BMKShortcutPack>()
        for (path in manifest.shortcuts) {
            val url = BMKStoreGuard.assetUrl(manifest.baseUrl, path) ?: continue
            runCatching { BMKShortcutPack.fromJson(JSONObject(fetchText(url)), manifest.baseUrl) }
                .getOrNull()?.let { out += it }
        }
        out
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** pack id -> the version that was imported. */
    fun bmkImported(context: Context): Map<String, String> = runCatching {
        prefs(context).all.entries
            .mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
            .toMap()
    }.getOrDefault(emptyMap())

    fun bmkMarkImported(context: Context, pack: BMKShortcutPack) {
        runCatching { prefs(context).edit().putString(pack.id, pack.version).apply() }
    }

    /**
     * Downloads the pack and merges it in. A `.bmkshortcuts` container is decoded; a plain text
     * file still imports, exactly as it does from the phone.
     */
    fun bmkInstall(context: Context, pack: BMKShortcutPack): Result<TextReplacementManager.ImportResult> =
        runCatching {
            if (!BMKStoreGuard.isValidId(pack.id)) throw java.io.IOException("refusing unsafe pack id")
            val bytes = BMKStoreHttp.bytes(pack.fileUrl, MAX_BYTES)
            val lines = ShortcutFile.decode(bytes, ShortcutFile.SHORTCUTS)
                ?: String(bytes, Charsets.UTF_8).lines()
            TextReplacementManager(context).importPairs(lines)
        }
}
