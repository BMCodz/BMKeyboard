/*
 * BMKeyboard - BMK Theme Store
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.store

// Theme files use the custom .bmktheme extension to distinguish them from
// regular JSON. The content is still standard JSON (parsed with org.json).
// Legacy .json theme files are still readable for backward compatibility.

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads, stores, and lists BMCodz keyboard themes.
 * Uses org.json (built into Android) so no new dependency is needed.
 *
 * @author BMCodz
 */
object BMKThemeRepository {

    const val THEME_EXT = ".bmktheme"
    const val LEGACY_THEME_EXT = ".json"

    const val OFFICIAL_REPO =
        "https://raw.githubusercontent.com/BMCodz/BMKeyboard/main/store/manifest.json"

    fun bmkFetchManifest(
        url: String = OFFICIAL_REPO,
        fetchText: (String) -> String = BMKThemeRepository::bmkHttpGet,
    ): Result<BMKManifest> = runCatching {
        val root = JSONObject(fetchText(url))
        BMKManifest(
            name = root.optString("name", "BM Keyboard Official Store"),
            author = root.optString("author", "BMCodz"),
            version = root.optString("version", "1.0.0"),
            // The manifest is remote content, so its baseUrl is only used when it lands inside
            // the pinned store origin. Anything else - the old repo, a typo, a value from a
            // stale cached manifest - falls back to the pinned base instead of producing URLs
            // the guard would silently drop, which would empty every tab with no explanation.
            baseUrl = root.optString("baseUrl", "").trim()
                .takeIf { BMKStoreGuard.assetUrl(it, "manifest.json") != null }
                ?: BMKStoreGuard.PINNED_BASE,
            themes = root.optJSONArray("themes").bmkToStringList(),
            fonts = root.optJSONArray("fonts").bmkToStringList(),
            sounds = root.optJSONArray("sounds").bmkToStringList(),
            stickers = root.optJSONArray("stickers").bmkToStringList(),
            shortcuts = root.optJSONArray("shortcuts").bmkToStringList()
        )
    }

    fun bmkFetchTheme(
        baseUrl: String,
        path: String,
        fetchText: (String) -> String = BMKThemeRepository::bmkHttpGet,
    ): Result<BMKTheme> = runCatching {
        val full = if (path.startsWith("http")) path else baseUrl.trimEnd('/') + "/" + path.trimStart('/')
        val o = JSONObject(fetchText(full))
        val colorsObj = o.optJSONObject("colors") ?: JSONObject()
        val imagesObj = o.optJSONObject("images")

        BMKTheme(
            id = o.getString("id"),
            name = o.getString("name"),
            author = o.optString("author", "BMCodz"),
            type = o.optString("type", "color"),
            version = o.optString("version", "1.0.0"),
            sizeKb = o.optInt("sizeKb", 0),
            license = o.optString("license", "CC0-1.0"),
            tags = o.optJSONArray("tags").bmkToStringList(),
            previewUrl = bmkResolveUrl(baseUrl, o.optString("previewUrl", null)),
            description = o.optString("description", ""),
            colors = BMKThemeColors(
                keyboardBackground = colorsObj.optString("keyboardBackground", "#000000"),
                keyFace = colorsObj.optString("keyFace", "#1C1C1E"),
                keyLabel = colorsObj.optString("keyLabel", "#FFFFFF"),
                accentBlue = colorsObj.optString("accentBlue", "#0A84FF"),
                panelHighlight = colorsObj.optString("panelHighlight", "#3A3A3C"),
                returnKey = colorsObj.optString("returnKey", "#0A84FF"),
                suggestionBar = colorsObj.optString("suggestionBar", "#1C1C1E"),
                keyBackgroundPressed = colorsObj.optString("keyBackgroundPressed", null),
                modifierKey = colorsObj.optString("modifierKey", null),
                textSecondary = colorsObj.optString("textSecondary", null),
                suggestionText = colorsObj.optString("suggestionText", null),
                bottomIcon = colorsObj.optString("bottomIcon", null),
                returnKeyText = colorsObj.optString("returnKeyText", null),
                separator = colorsObj.optString("separator", null)
            ),
            images = imagesObj?.let {
                BMKThemeImages(
                    keyFaceUrl = bmkResolveUrl(baseUrl, it.optString("keyFaceUrl", null)),
                    backgroundUrl = bmkResolveUrl(baseUrl, it.optString("backgroundUrl", null))
                )
            }
        )
    }

    fun bmkListInstalled(context: Context): List<BMKTheme> {
        val dir = bmkThemesDir(context)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.isFile && (f.name.endsWith(THEME_EXT) || f.name.endsWith(LEGACY_THEME_EXT)) }
            ?.mapNotNull { f -> runCatching { bmkParseTheme(f.readText()) }.getOrNull() }
            ?.sortedBy { it.name }
            ?: emptyList()
    }

    /**
     * Installed themes already parsed, by file path and last-modified stamp. Settings asks for the
     * active theme's name while it composes its rows, which meant reading and parsing the theme
     * file on the main thread for every frame that row was drawn (v7.20).
     */
    private val installedMemo = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, BMKTheme>>()

    fun bmkFindInstalled(context: Context, themeId: String): BMKTheme? {
        if (themeId.isBlank()) return null
        val dir = bmkThemesDir(context)
        val newFile = File(File(dir, themeId), "$themeId$THEME_EXT")
        val legacyFile = File(File(dir, themeId), "$themeId$LEGACY_THEME_EXT")
        val f = when {
            newFile.exists() -> newFile
            legacyFile.exists() -> legacyFile
            else -> return null
        }
        val path = f.absolutePath
        val stamp = f.lastModified()
        installedMemo[path]?.let { if (it.first == stamp) return it.second }
        return runCatching { bmkParseTheme(f.readText()) }.getOrNull()
            ?.also { installedMemo[path] = stamp to it }
    }

    /**
     * Downloads a theme and saves it to disk. Missing preview images are NOT a failure:
     * they're optional decoration, and a colour theme must install even if its
     * preview.png URL returns 404 (which the current manifest does — no previews/ folder
     * in the repo yet).
     */
    fun bmkInstall(context: Context, theme: BMKTheme, onProgress: (Int) -> Unit = {}): Result<Unit> = runCatching {
        val dir = File(bmkThemesDir(context), theme.id).apply { mkdirs() }

        val saved = theme.copy(
            localPreviewPath = theme.previewUrl?.let { url -> bmkSaveImage(dir, "preview.png", url, onProgress) },
            localKeyFacePath = theme.images?.keyFaceUrl?.let { url -> bmkSaveImage(dir, "keyface.png", url, onProgress) },
            localBackgroundPath = theme.images?.backgroundUrl?.let { url -> bmkSaveImage(dir, "background.png", url, onProgress) }
        )

        File(dir, "${theme.id}$THEME_EXT").writeText(bmkToJson(saved))
        // Remove any legacy .json copy so the same theme isn't listed twice.
        File(dir, "${theme.id}$LEGACY_THEME_EXT").takeIf { it.exists() }?.delete()
        onProgress(100)
    }

    fun bmkUninstall(context: Context, themeId: String) {
        File(bmkThemesDir(context), themeId).deleteRecursively()
    }

    private fun bmkThemesDir(context: Context): File =
        File(context.filesDir, "bm_themes").apply { mkdirs() }

    /**
     * Tries to download [url] into [dir]/[name]. Returns the absolute path on success,
     * null on any failure (404, no network, timeout, disk error). The caller decides
     * whether a missing image is fatal — for themes, it isn't.
     */
    private fun bmkSaveImage(dir: File, name: String, url: String, onProgress: (Int) -> Unit): String? {
        return runCatching {
            val out = File(dir, name)
            bmkDownloadToFile(url, out, onProgress)
            out.absolutePath
        }.getOrNull()
    }

    internal fun bmkHttpGet(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            instanceFollowRedirects = true
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code for $url")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    internal fun bmkDownloadToFile(url: String, out: File, onProgress: (Int) -> Unit) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            instanceFollowRedirects = true
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code for $url")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(8 * 1024)
                    var sum = 0L
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        sum += read
                        if (total > 0) onProgress(((sum * 100) / total).toInt())
                    }
                }
            }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun JSONArray?.bmkToStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it, null) }
    }

    /**
     * Theme files use paths relative to the manifest's baseUrl ("themes/<id>/images/…"),
     * just like the manifest's own theme paths. bmkInstall downloads these directly, so
     * they must be absolute by the time the theme reaches it; an already-absolute URL is
     * left untouched.
     */
    internal fun bmkResolveUrl(baseUrl: String, path: String?): String? {
        if (path.isNullOrBlank()) return path
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        if (baseUrl.isBlank()) return path
        return baseUrl.trimEnd('/') + "/" + path.trimStart('/')
    }

    private fun bmkParseTheme(json: String): BMKTheme {
        val o = JSONObject(json)
        val c = o.optJSONObject("colors") ?: JSONObject()
        val img = o.optJSONObject("images")
        return BMKTheme(
            id = o.getString("id"),
            name = o.getString("name"),
            author = o.optString("author", "BMCodz"),
            type = o.optString("type", "color"),
            version = o.optString("version", "1.0.0"),
            sizeKb = o.optInt("sizeKb", 0),
            license = o.optString("license", "CC0-1.0"),
            tags = o.optJSONArray("tags").bmkToStringList(),
            previewUrl = o.optString("previewUrl", null),
            description = o.optString("description", ""),
            colors = BMKThemeColors(
                keyboardBackground = c.optString("keyboardBackground", "#000000"),
                keyFace = c.optString("keyFace", "#1C1C1E"),
                keyLabel = c.optString("keyLabel", "#FFFFFF"),
                accentBlue = c.optString("accentBlue", "#0A84FF"),
                panelHighlight = c.optString("panelHighlight", "#3A3A3C"),
                returnKey = c.optString("returnKey", "#0A84FF"),
                suggestionBar = c.optString("suggestionBar", "#1C1C1E"),
                keyBackgroundPressed = c.optString("keyBackgroundPressed", null),
                modifierKey = c.optString("modifierKey", null),
                textSecondary = c.optString("textSecondary", null),
                suggestionText = c.optString("suggestionText", null),
                bottomIcon = c.optString("bottomIcon", null),
                returnKeyText = c.optString("returnKeyText", null),
                separator = c.optString("separator", null)
            ),
            images = img?.let {
                BMKThemeImages(
                    keyFaceUrl = it.optString("keyFaceUrl", null),
                    backgroundUrl = it.optString("backgroundUrl", null)
                )
            },
            localPreviewPath = o.optString("localPreviewPath", null),
            localKeyFacePath = o.optString("localKeyFacePath", null),
            localBackgroundPath = o.optString("localBackgroundPath", null)
        )
    }

    private fun bmkToJson(t: BMKTheme): String = JSONObject().apply {
        put("id", t.id)
        put("name", t.name)
        put("author", t.author)
        put("type", t.type)
        put("version", t.version)
        put("sizeKb", t.sizeKb)
        put("license", t.license)
        put("tags", JSONArray(t.tags))
        put("previewUrl", t.previewUrl ?: "")
        put("description", t.description)
        put("colors", JSONObject().apply {
            put("keyboardBackground", t.colors.keyboardBackground)
            put("keyFace", t.colors.keyFace)
            put("keyLabel", t.colors.keyLabel)
            put("accentBlue", t.colors.accentBlue)
            put("panelHighlight", t.colors.panelHighlight)
            put("returnKey", t.colors.returnKey)
            put("suggestionBar", t.colors.suggestionBar)
            t.colors.keyBackgroundPressed?.let { put("keyBackgroundPressed", it) }
            t.colors.modifierKey?.let { put("modifierKey", it) }
            t.colors.textSecondary?.let { put("textSecondary", it) }
            t.colors.suggestionText?.let { put("suggestionText", it) }
            t.colors.bottomIcon?.let { put("bottomIcon", it) }
            t.colors.returnKeyText?.let { put("returnKeyText", it) }
            t.colors.separator?.let { put("separator", it) }
        })
        t.images?.let { img ->
            put("images", JSONObject().apply {
                put("keyFaceUrl", img.keyFaceUrl ?: "")
                put("backgroundUrl", img.backgroundUrl ?: "")
            })
        }
        put("localPreviewPath", t.localPreviewPath ?: "")
        put("localKeyFacePath", t.localKeyFacePath ?: "")
        put("localBackgroundPath", t.localBackgroundPath ?: "")
    }.toString(2)
}