/*
 * BMKeyboard - BMK Theme Store
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.store

import android.content.Context
import org.iosclone.keyboard.stickers.StickerImportResult
import org.iosclone.keyboard.stickers.StickerPack
import org.iosclone.keyboard.stickers.StickerPackArchive
import org.iosclone.keyboard.stickers.StickerPackStore
import org.iosclone.keyboard.stickers.whatsapp.WaStickersFile
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * The sticker half of the BMK Store.
 *
 * It reuses [BMKThemeRepository]'s manifest, HTTP and download plumbing; the
 * only new work is parsing sticker descriptors and handing the downloaded
 * archive to the importers. Installed packs live in [StickerPackStore], exactly
 * where a locally imported pack does, and are tagged `store:<id>` so the Store
 * can show them as installed and never silently duplicates one.
 */
object BMKStickerRepository {

    private val ARCHIVE_EXTENSIONS = setOf("wastickers", "wmstickers", "zip")

    fun sourceId(pack: BMKStickerPack): String = "store:${pack.id}"

    fun installedPack(context: Context, pack: BMKStickerPack): StickerPack? {
        val source = sourceId(pack)
        return StickerPackStore.get(context).packs().firstOrNull { it.source == source }
    }

    fun isInstalled(context: Context, pack: BMKStickerPack): Boolean =
        installedPack(context, pack) != null

    /**
     * Fetches every sticker entry in [manifest]. A descriptor that fails to
     * parse is skipped, so one broken store entry cannot empty the whole tab.
     */
    fun fetchPacks(
        manifest: BMKManifest,
        fetchText: (String) -> String = BMKThemeRepository::bmkHttpGet,
    ): Result<List<BMKStickerPack>> = runCatching {
        val packs = ArrayList<BMKStickerPack>()
        for (path in manifest.stickers) {
            runCatching { fetchOne(manifest.baseUrl, path, fetchText) }
                .getOrNull()
                ?.let { packs += it }
        }
        packs
    }

    private fun fetchOne(
        baseUrl: String,
        path: String,
        fetchText: (String) -> String,
    ): BMKStickerPack? {
        val resolved = resolve(baseUrl, path) ?: return null
        if (extensionOf(resolved) in ARCHIVE_EXTENSIONS) return directPack(resolved)
        val text = fetchText(resolved)
        return parseDescriptor(text, baseUrl, resolved)
    }

    /** Parses one sticker descriptor; package-visible so tests can exercise it. */
    internal fun parseDescriptor(text: String, baseUrl: String, descriptorUrl: String): BMKStickerPack? =
        runCatching {
            val o = JSONObject(text)
            val filePath = o.optString("fileUrl", null)
                ?: o.optString("file", null)
                ?: o.optString("url", null)
                ?: return null
            val fileUrl = resolve(baseUrl, descriptorUrl, filePath) ?: return null
            val id = o.optString("id", null)?.takeIf { it.isNotBlank() }
                ?: fileUrl.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
            BMKStickerPack(
                id = id,
                name = o.optString("name", null)?.takeIf { it.isNotBlank() } ?: id,
                author = o.optString("author", "BMCodz"),
                version = o.optString("version", "1.0.0"),
                sizeKb = o.optInt("sizeKb", 0),
                license = o.optString("license", "CC0-1.0"),
                tags = o.optJSONArray("tags")?.let { array ->
                    (0 until array.length()).mapNotNull { array.optString(it, null) }
                }.orEmpty(),
                previewUrl = resolve(baseUrl, descriptorUrl, o.optString("previewUrl", null)),
                description = o.optString("description", ""),
                fileUrl = fileUrl,
                fileFormat = o.optString("fileFormat", extensionOf(fileUrl)),
            )
        }.getOrNull()

    /**
     * Downloads the pack and registers it with [StickerPackStore].
     *
     * [download] is injectable so tests never touch the network. The temporary
     * archive is always deleted; the imported pack is what stays.
     */
    fun install(
        context: Context,
        pack: BMKStickerPack,
        now: Long = System.currentTimeMillis(),
        download: (String, File) -> Unit = { url, out ->
            BMKThemeRepository.bmkDownloadToFile(url, out) {}
        },
    ): Result<StickerPack> = runCatching {
        val dir = File(context.cacheDir, "sticker_store").apply { mkdirs() }
        val temp = File(dir, "${pack.id.replace(Regex("[^A-Za-z0-9._-]"), "_")}.zip")
        try {
            download(pack.fileUrl, temp)
            if (!temp.isFile || temp.length() == 0L) {
                throw IOException("The pack download is empty.")
            }
            val store = StickerPackStore.get(context)
            val source = sourceId(pack)
            val whatsapp = temp.inputStream().use { input ->
                WaStickersFile.import(input, store, pack.name, now, source)
            }
            val result = if (whatsapp is StickerImportResult.NotAStickerPack) {
                StickerPackArchive.import(
                    input = temp.inputStream(),
                    store = store,
                    defaultName = pack.name,
                    now = now,
                    sourceOverride = source,
                )
            } else {
                whatsapp
            }
            when (result) {
                is StickerImportResult.Imported -> result.pack
                is StickerImportResult.NoStickers ->
                    throw IOException(result.repairs.firstOrNull() ?: "The pack holds no usable sticker.")
                StickerImportResult.TooManyPacks ->
                    throw IOException("The pack limit is reached. Delete a pack first.")
                StickerImportResult.NotAStickerPack ->
                    throw IOException("That file is not a sticker pack.")
                StickerImportResult.Failed ->
                    throw IOException("The pack could not be read.")
            }
        } finally {
            temp.delete()
        }
    }

    /** Deletes the installed copy of [pack], if there is one. */
    fun uninstall(context: Context, pack: BMKStickerPack) {
        val installed = installedPack(context, pack) ?: return
        StickerPackStore.get(context).deletePack(installed.id)
    }

    private fun resolve(baseUrl: String, path: String?): String? =
        BMKThemeRepository.bmkResolveUrl(baseUrl, path)

    /**
     * Resolves [path] against the manifest's base URL, falling back to the
     * descriptor's own directory when the manifest names no base URL.
     */
    private fun resolve(baseUrl: String, descriptorUrl: String, path: String?): String? {
        if (path.isNullOrBlank()) return null
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        val fromBase = resolve(baseUrl, path)
        if (!fromBase.isNullOrBlank()) return fromBase
        val parent = descriptorUrl.substringBeforeLast('/', "")
        return if (parent.isBlank()) path else "$parent/${path.trimStart('/')}"
    }

    private fun extensionOf(url: String): String =
        url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase()

    private fun directPack(url: String): BMKStickerPack {
        val file = url.substringBefore('?').substringAfterLast('/')
        val stem = file.substringBeforeLast('.').ifBlank { "stickers" }
        val id = stem.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return BMKStickerPack(
            id = id,
            name = stem,
            fileUrl = url,
            fileFormat = extensionOf(url),
        )
    }
}
