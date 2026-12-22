/*
 * BM Keyboard - the .wmstickers pack file
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** What came of reading a `.wmstickers` file. */
sealed interface StickerImportResult {
    /**
     * [repairs] lists what the reader had to leave out on the way in. The lines are plain text
     * here; the settings layer is what shows them.
     */
    data class Imported(val pack: StickerPack, val repairs: List<String>) : StickerImportResult

    /** No manifest at all, or one for something else. */
    data object NotAStickerPack : StickerImportResult

    /**
     * A manifest that added up but produced nothing usable. It gets its own result instead of an
     * `Imported` pack with no stickers: an empty pack installs, shows up in the list, and holds
     * nothing, which looks like the app lost the pictures.
     */
    data class NoStickers(val repairs: List<String>) : StickerImportResult

    /** [StickerPackStore.MAX_PACKS] reached. */
    data object TooManyPacks : StickerImportResult

    /** The archive could not be read, or there was nowhere to write. */
    data object Failed : StickerImportResult
}

/**
 * A pack as a file that can be shared: a ZIP with a `pack.json` manifest and the images beside it.
 *
 * ```
 * mypack.wmstickers
 * ├── pack.json
 * └── stickers/<fileName>
 * ```
 *
 * **An entry name is never used as a path.** Every image is written to a name built from a newly
 * minted sticker id, so `../` in an entry name, or in a manifest `fileName`, cannot leave the pack
 * folder.
 *
 * Reading is looser than writing, on purpose: stickers may sit under `pack` or at the top level, an
 * image may be named `fileName` or `file`, the keyword list may be `keywords` or `emojis`, and a
 * source may include a folder. A hand-built pack should not fail over one entry, so what does not
 * fit is repaired and reported.
 */
object StickerPackArchive {

    const val FORMAT = "wmkeyboard-stickers"
    const val VERSION = 1
    const val FILE_EXTENSION = "wmstickers"
    const val MIME_TYPE = "application/zip"
    const val MANIFEST = "pack.json"

    private const val STICKER_DIR = "stickers/"

    val IMPORT_MIME_TYPES = arrayOf(
        "application/zip",
        "application/x-zip-compressed",
        "application/octet-stream",
    )

    fun fileName(pack: StickerPack): String {
        val stem = pack.name.ifBlank { "stickers" }
            .replace(Regex("[^\\p{L}\\p{N} _-]"), "")
            .trim()
            .ifBlank { "stickers" }
        return "$stem.$FILE_EXTENSION"
    }

    /**
     * Writes [pack] and its images to [out]. A sticker whose file has gone missing is skipped:
     * exporting is not the moment to fail over one image.
     */
    fun write(
        out: OutputStream,
        pack: StickerPack,
        appVersion: Int,
        appVersionName: String,
        fileFor: (CustomSticker) -> File?,
    ) {
        val present = pack.stickers.filter { fileFor(it)?.isFile == true }
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            val root = JSONObject().apply {
                put("format", FORMAT)
                put("version", VERSION)
                put("appVersion", appVersion)
                put("appVersionName", appVersionName)
                put("pack", packJson(pack.copy(stickers = present)))
            }
            zip.write(root.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            for (sticker in present) {
                val file = fileFor(sticker) ?: continue
                zip.putNextEntry(ZipEntry(STICKER_DIR + sticker.fileName))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Reads a pack from [input] and registers it under a new id, so importing the same file twice
     * cannot collide with itself.
     *
     * [normalize] turns raw bytes into storable sticker bytes. The default sends them through
     * [StickerMediaProcessor], which leaves a conforming still alone, converts other stills to
     * WebP, and keeps APNG, TGS, GIF and WebM byte for byte.
     */
    fun import(
        input: InputStream,
        store: StickerPackStore,
        defaultName: String,
        now: Long = System.currentTimeMillis(),
        sourceOverride: String? = null,
        normalize: (ByteArray) -> ProcessedSticker? = { bytes ->
            (StickerMediaProcessor.process(bytes) as? StickerMediaProcessor.Result.Ok)?.sticker
        },
    ): StickerImportResult {
        val staging = store.stagingDir() ?: return StickerImportResult.Failed
        var packDir: File? = null
        var registered = false
        try {
            val unpacked = StickerArchive.unpack(input, staging, texts = setOf(MANIFEST))
            val manifestText = unpacked.texts[MANIFEST]
            if (!unpacked.read && manifestText == null) return StickerImportResult.Failed

            val envelope = manifestText?.let { parseEnvelope(it) } ?: return StickerImportResult.NotAStickerPack
            if (envelope.format != FORMAT) return StickerImportResult.NotAStickerPack
            if (envelope.stickers.isEmpty()) {
                return StickerImportResult.NoStickers(listOf("The pack lists no stickers."))
            }

            val packId = store.freePackId(now)
            val dir = store.packDir(packId) ?: return StickerImportResult.Failed
            packDir = dir

            val repairs = ArrayList<String>()
            val kept = ArrayList<CustomSticker>()
            for (declared in envelope.stickers) {
                if (kept.size >= StickerPackStore.MAX_STICKERS_PER_PACK) {
                    repairs.add("Only the first ${StickerPackStore.MAX_STICKERS_PER_PACK} stickers were kept.")
                    break
                }
                val label = declared.label()
                if (declared.source.isEmpty()) {
                    repairs.add("\"$label\" names no image.")
                    continue
                }
                val image = unpacked.files.entryFor(declared.source)
                if (image == null) {
                    repairs.add("\"$label\" names an image the file does not contain.")
                    continue
                }
                val bytes = runCatching { image.readBytes() }.getOrNull()
                if (bytes == null) {
                    repairs.add("\"$label\" could not be read.")
                    continue
                }
                val processed = runCatching { normalize(bytes) }.getOrNull()
                if (processed == null) {
                    repairs.add("\"$label\" is not an image this build can store.")
                    continue
                }

                val id = StickerPackStore.newStickerId()
                val name = StickerPackStore.fileNameFor(id, processed.format)
                val saved = runCatching {
                    File(dir, name).writeBytes(processed.bytes)
                    true
                }.getOrDefault(false)
                if (!saved) {
                    repairs.add("\"$label\" could not be saved.")
                    continue
                }

                kept.add(
                    CustomSticker(
                        id = id,
                        fileName = name,
                        mime = processed.mime,
                        name = declared.name.trim(),
                        keywords = (declared.emojis + declared.keywords).distinct(),
                        animated = processed.animated,
                        format = processed.format,
                        aspectRatio = processed.aspectRatio,
                        addedAt = if (declared.addedAt > 0) declared.addedAt else now,
                    )
                )
            }

            if (kept.isEmpty()) {
                return StickerImportResult.NoStickers(
                    repairs.ifEmpty { listOf("Nothing in the file matched what its manifest lists.") },
                )
            }

            val pack = StickerPack(
                id = packId,
                name = envelope.name.trim().ifBlank { defaultName },
                stickers = kept,
                createdAt = now,
                source = (sourceOverride ?: envelope.source).take(StickerPack.MAX_SOURCE_LENGTH),
            )
            val stored = store.adoptPack(pack) ?: return StickerImportResult.TooManyPacks
            registered = true
            return StickerImportResult.Imported(stored, repairs)
        } catch (_: Exception) {
            return StickerImportResult.Failed
        } finally {
            if (!registered) packDir?.deleteRecursively()
            staging.deleteRecursively()
        }
    }

    // ---- writing -------------------------------------------------------

    private fun packJson(pack: StickerPack): JSONObject = JSONObject().apply {
        put("id", pack.id)
        put("name", pack.name)
        put("createdAt", pack.createdAt)
        put("source", pack.source)
        put("stickers", JSONArray().apply { pack.stickers.forEach { put(stickerJson(it)) } })
    }

    private fun stickerJson(sticker: CustomSticker): JSONObject = JSONObject().apply {
        put("id", sticker.id)
        put("fileName", sticker.fileName)
        put("mime", sticker.mime)
        put("format", sticker.format.name)
        put("name", sticker.name)
        put("emojis", JSONArray().apply { sticker.keywords.forEach { put(it) } })
        put("animated", sticker.animated)
        put("aspectRatio", sticker.aspectRatio.toDouble())
        put("addedAt", sticker.addedAt)
    }

    // ---- reading -------------------------------------------------------

    private class Envelope(
        val format: String,
        val name: String,
        val source: String,
        val stickers: List<DeclaredSticker>,
    )

    private class DeclaredSticker(
        val id: String,
        val fileName: String,
        val file: String,
        val mime: String,
        val name: String,
        val emojis: List<String>,
        val keywords: List<String>,
        val animated: Boolean,
        val format: String,
        val aspectRatio: Double,
        val addedAt: Long,
    ) {
        /**
         * How this sticker names its image: a key to look up among the archive's entries, and
         * nothing else. The file it is actually written to always comes from a new sticker id.
         */
        val source: String get() = fileName.ifBlank { file }.trim()

        fun label(): String = name.ifBlank { source }.ifBlank { id }
    }

    private fun parseEnvelope(text: String): Envelope? = runCatching {
        val root = JSONObject(text)
        val pack = root.optJSONObject("pack") ?: JSONObject()
        val array = pack.optJSONArray("stickers") ?: root.optJSONArray("stickers") ?: JSONArray()

        val declared = ArrayList<DeclaredSticker>(array.length())
        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: continue
            declared.add(
                DeclaredSticker(
                    id = entry.optString("id"),
                    fileName = entry.optString("fileName"),
                    file = entry.optString("file"),
                    mime = entry.optString("mime"),
                    name = entry.optString("name"),
                    emojis = entry.stringList("emojis"),
                    keywords = entry.stringList("keywords"),
                    animated = entry.optBoolean("animated", false),
                    format = entry.optString("format"),
                    aspectRatio = entry.optDouble("aspectRatio", 1.0),
                    addedAt = entry.optLong("addedAt", 0L),
                )
            )
        }

        Envelope(
            format = root.optString("format"),
            name = pack.optString("name"),
            source = pack.optString("source"),
            stickers = declared,
        )
    }.getOrNull()

    /**
     * Finds the entry a manifest line names. It tries the name as written, that name under
     * `stickers/`, and then its bare tail, so `stickers/a.png`, `a.png` and `images/a.png` all find
     * `stickers/a.png`.
     *
     * Matching on the tail is safe because the value never becomes a path: what comes back is a
     * file this importer staged itself, under a name it chose.
     */
    private fun Map<String, File>.entryFor(source: String): File? {
        this[source]?.let { return it }
        this[STICKER_DIR + source]?.let { return it }

        val tail = source.substringAfterLast('/').substringAfterLast('\\')
        if (tail.isEmpty() || tail == source) return null
        this[tail]?.let { return it }
        this[STICKER_DIR + tail]?.let { return it }

        for ((name, file) in entries) {
            if (name.substringAfterLast('/').substringAfterLast('\\') == tail) return file
        }
        return null
    }

    private fun JSONObject.stringList(key: String): List<String> {
        val array = optJSONArray(key) ?: return emptyList()
        val values = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val value = array.optString(i)
            if (value.isNotBlank()) values.add(value)
        }
        return values
    }
}
