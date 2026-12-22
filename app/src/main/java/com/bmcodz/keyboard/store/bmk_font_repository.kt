/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

import android.content.Context
import com.bmcodz.keyboard.settings.CustomFonts
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Store fonts: read the manifest's "fonts" entries, download the .ttf, and hand
 * it to CustomFonts.importBytes - the importer the Key Font sheet already uses -
 * so a store font is an ordinary imported font: same folder, same checks, same
 * "custom:<file>" choice value that Motion.typefaceFor already understands.
 *
 * CustomFonts decides what a font is (sfnt header, table directory, cmap with
 * the letters the keys show), so this file never duplicates those checks.
 *
 * A small record per installed pack (filesDir/bmkFonts/<pack id>.json) maps the
 * store id to the CustomFonts choice value, because the file CustomFonts ends up
 * with is named from the font, not from the pack id.
 */
object BMKFontRepository {

    private const val INDEX_DIR = "bmkFonts"

    /** Every entry in manifest.fonts; broken or unsafe entries are skipped. */
    fun bmkFetchFontPacks(
        manifest: BMKManifest,
        fetchText: (String) -> String = { url -> BMKStoreHttp.text(url) },
    ): Result<List<BMKFontPack>> = runCatching {
        val out = ArrayList<BMKFontPack>()
        for (path in manifest.fonts) {
            if (out.size >= BMKStoreGuard.MAX_ENTRIES) break
            val url = BMKStoreGuard.assetUrl(manifest.baseUrl, path) ?: continue
            val pack = runCatching {
                BMKFontPack.fromJson(JSONObject(fetchText(url)), manifest.baseUrl)
            }.getOrNull()
            if (pack != null) out.add(pack)
        }
        out
    }

    /**
     * pack id -> CustomFonts choice value ("custom:Cairo.ttf").
     *
     * A record whose font file has gone (deleted in Key Font, app data cleared)
     * is left out, so the store shows that pack as not installed instead of
     * offering a Use that would fall back to the default typeface.
     */
    fun bmkInstalledFonts(context: Context): Map<String, String> {
        val files = File(context.filesDir, INDEX_DIR).listFiles() ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (f in files) {
            if (!f.isFile || !f.name.endsWith(".json")) continue
            val packId = f.name.removeSuffix(".json")
            if (!BMKStoreGuard.isValidId(packId)) continue
            val fontId = runCatching { JSONObject(f.readText()).optString("fontId") }.getOrNull()
            if (fontId.isNullOrBlank()) continue
            if (CustomFonts.fileFor(context, fontId)?.isFile != true) continue
            out[packId] = fontId
        }
        return out
    }

    /**
     * Downloads the font and imports it with CustomFonts. Returns the choice
     * value to store in prefs.keyFont. Installing writes no preference: the
     * keyboard font only changes when the user taps Use.
     */
    fun bmkInstallFont(context: Context, pack: BMKFontPack): Result<String> = runCatching {
        if (!BMKStoreGuard.isValidId(pack.id)) throw IOException("refusing unsafe font id")
        val body = BMKStoreHttp.bytes(pack.fileUrl, BMKStoreGuard.MAX_FONT_BYTES)
        if (!BMKStoreGuard.looksLikeFont(body)) throw IOException("that download is not a font file")
        val ext = BMKStoreGuard.safeExtension(pack.fileFormat, setOf("ttf", "otf"), "ttf")
        when (val r = CustomFonts.importBytes(context, body, pack.name + "." + ext)) {
            is CustomFonts.Result.Ok -> {
                val dir = File(context.filesDir, INDEX_DIR).apply { mkdirs() }
                val record = JSONObject()
                    .put("id", pack.id)
                    .put("name", pack.name)
                    .put("fontId", r.font.id)
                    .put("installedAt", System.currentTimeMillis())
                BMKStoreHttp.writeTo(
                    BMKStoreGuard.childOf(dir, pack.id + ".json"),
                    record.toString().toByteArray(Charsets.UTF_8)
                )
                r.font.id
            }
            is CustomFonts.Result.Failed -> throw IOException(bmkProblem(r.problem))
        }
    }

    /** Removes the imported font and its record. The caller resets prefs.keyFont if it was active. */
    fun bmkUninstallFont(context: Context, packId: String): Result<Unit> = runCatching {
        if (!BMKStoreGuard.isValidId(packId)) throw IOException("refusing unsafe font id")
        val fontId = bmkInstalledFonts(context)[packId] ?: throw IOException("that font is not installed")
        val file = CustomFonts.fileFor(context, fontId) ?: throw IOException("the font file is gone")
        CustomFonts.delete(context, CustomFonts.Font(fontId, packId, file))
        File(File(context.filesDir, INDEX_DIR), packId + ".json").delete()
        Unit
    }

    /** The same wording the Key Font sheet uses for these problems. */
    private fun bmkProblem(p: CustomFonts.Problem): String = when (p) {
        CustomFonts.Problem.NOT_A_FONT -> "that file is not a font Android can use"
        CustomFonts.Problem.TOO_BIG -> "the font is over the 10 MB import limit"
        CustomFonts.Problem.NO_LETTERS -> "the font has none of the letters the keys show"
        CustomFonts.Problem.UNREADABLE -> "the font file could not be read"
    }
}
