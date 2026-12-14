/*
 * Derived from WMKeyboard (https://github.com/wasi-master/wmkeyboard).
 * Copyright (c) 2026 Wasi Master.
 * Licensed under the MIT License; see docs/STICKER_LICENSES.md.
 */
package org.iosclone.keyboard.stickers

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The outcome of reading a `.wmstickers` file. */
sealed interface StickerImportResult {
    /**
     * [repairs] says what the reader had to drop on the way in. Each line is
     * plain text for now; the settings layer localises it.
     */
    data class Imported(val pack: StickerPack, val repairs: List<String>) : StickerImportResult

    /** No manifest, or a manifest for something else entirely. */
    data object NotAStickerPack : StickerImportResult

    /**
     * A valid manifest that yielded no usable stickers. Its own result rather
     * than an `Imported` pack with an empty list: an empty pack installs
     * successfully, appears in the list, and contains nothing, which reads as
     * the app losing the images.
     */
    data class NoStickers(val repairs: List<String>) : StickerImportResult

    /** [StickerPackStore.MAX_PACKS] reached. */
    data object TooManyPacks : StickerImportResult

    /** Unreadable archive, or nowhere to write. */
    data object Failed : StickerImportResult
}

/**
 * A sticker pack as a shareable file: a ZIP holding a `pack.json` manifest and
 * the sticker images beside it.
 *
 * ```
 * mypack.wmstickers
 * ├── pack.json
 * └── stickers/<fileName>
 * ```
 *
 * **Entry names are never used as paths.** Every file is written to a name
 * derived from a freshly generated sticker id, so neither `../` in an entry
 * name nor `../` in a manifest `fileName` can escape the pack directory.
 *
 * The reader is deliberately looser than the writer, matching the reference
 * implementation: stickers may sit inside `pack` or at the top level, a file
 * may be called `fileName` or `file`, the keyword list may be `keywords` or
 * `emojis`, and a source may be a path. Everything is repaired and reported
 * rather than refused, since a hand-built pack shouldn't fail on one entry.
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
     * Writes [pack] and its images to [out]. Stickers whose file has gone
     * missing are skipped — exporting is not the moment to fail over one.
     */
    fun write(
        out: OutputStream,
        pack: StickerPack,
        appVersion: Int,
        appVersionName: String,
        fileFor: (CustomSticker) -> File?,
    ) {
        ZipOutputStream(out.buffered()).use { zip ->
            val present = pack.stickers.filter { fileFor(it)?.isFile == true }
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
     * Reads a pack out of [input] and registers it with [store] under a fresh
     * id, so importing the same file twice can never collide with itself.
     *
     * [normalize] turns raw bytes into storable sticker bytes; the default
     * runs them through [StickerMediaProcessor], which keeps conforming stills
     * untouched, converts stills to WebP, and preserves APNG, TGS, GIF and
     * WebM byte for byte.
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
        var adopted = false
        try {
            val unpacked = StickerArchive.unpack(input, staging, texts = setOf(MANIFEST))
            val manifestText = unpacked.texts[MANIFEST]
            if (!unpacked.read && manifestText == null) return StickerImportResult.Failed
            val envelope = manifestText?.let { parseEnvelope(it) }
                ?: return StickerImportResult.NotAStickerPack
            if (envelope.format != FORMAT) return StickerImportResult.NotAStickerPack
            if (envelope.stickers.isEmpty()) {
                return StickerImportResult.NoStickers(listOf("The pack names no stickers."))
            }

            val packId = store.freePackId(now)
            val dir = store.packDir(packId) ?: return StickerImportResult.Failed
            packDir = dir

            val repairs = ArrayList<String>()
            val kept = ArrayList<CustomSticker>()
            for (declared in envelope.stickers) {
                if (kept.size >= StickerPackStore.MAX_STICKERS_PER_PACK) {
                    repairs += "Kept the first ${StickerPackStore.MAX_STICKERS_PER_PACK} stickers; the rest were left out."
                    break
                }
                val source = declared.source
                if (source.isEmpty()) {
                    repairs += "\"${declared.label()}\" names no image."
                    continue
                }
                val file = unpacked.files.lookUp(source)
                if (file == null) {
                    repairs += "\"${declared.label()}\" names an image the archive does not hold."
                    continue
                }
                val bytes = runCatching { file.readBytes() }.getOrNull()
                if (bytes == null) {
                    repairs += "\"${declared.label()}\" could not be read."
                    continue
                }
                val processed = runCatching { normalize(bytes) }.getOrNull()
                if (processed == null) {
                    repairs += "\"${declared.label()}\" is not an image this build can store."
                    continue
                }
                val id = StickerPackStore.newStickerId()
                val fileName = StickerPackStore.fileNameFor(id, processed.format)
                val written = runCatching { File(dir, fileName).writeBytes(processed.bytes); true }.getOrDefault(false)
                if (!written) {
                    repairs += "\"${declared.label()}\" could not be saved."
                    continue
                }
                kept += CustomSticker(
                    id = id,
                    fileName = fileName,
                    mime = processed.mime,
                    name = declared.name.trim(),
                    keywords = (declared.emojis + declared.keywords).distinct(),
                    animated = processed.animated,
                    format = processed.format,
                    aspectRatio = processed.aspectRatio,
                    addedAt = if (declared.addedAt > 0) declared.addedAt else now,
                )
            }

            if (kept.isEmpty()) {
                return StickerImportResult.NoStickers(
                    repairs.ifEmpty { listOf("The archive holds no image the manifest names.") },
                )
            }
            val pack = StickerPack(
                id = packId,
                name = envelope.name.trim().ifBlank { defaultName },
                stickers = kept,
                createdAt = now,
                source = (sourceOverride ?: envelope.source).take(StickerPack.MAX_SOURCE_LENGTH),
            )
            val registered = store.adoptPack(pack) ?: return StickerImportResult.TooManyPacks
            adopted = true
            return StickerImportResult.Imported(registered, repairs)
        } catch (_: Exception) {
            return StickerImportResult.Failed
        } finally {
            if (!adopted) packDir?.deleteRecursively()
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
         * How this sticker names its image. A lookup key into the archive's
         * entry names and nothing else — the file it is written to is always
         * derived from a freshly minted sticker id.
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
            val o = array.optJSONObject(i) ?: continue
            declared += DeclaredSticker(
                id = o.optString("id"),
                fileName = o.optString("fileName"),
                file = o.optString("file"),
                mime = o.optString("mime"),
                name = o.optString("name"),
                emojis = o.stringList("emojis"),
                keywords = o.stringList("keywords"),
                animated = o.optBoolean("animated", false),
                format = o.optString("format"),
                aspectRatio = o.optDouble("aspectRatio", 1.0),
                addedAt = o.optLong("addedAt", 0L),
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
     * Finds the archive entry a manifest entry names, trying what it said, that
     * name under `stickers/`, and — last — its bare tail, so `stickers/a.png`,
     * `a.png` and `images/a.png` all find `stickers/a.png`.
     *
     * Matching on the tail is safe because the value never becomes a path: the
     * result is a staged file this importer wrote itself under a name it chose.
     */
    private fun Map<String, File>.lookUp(source: String): File? {
        this[source]?.let { return it }
        this[STICKER_DIR + source]?.let { return it }
        val tail = source.substringAfterLast('/').substringAfterLast('\\')
        if (tail.isEmpty() || tail == source) return null
        return this[tail] ?: this[STICKER_DIR + tail] ?: entries
            .firstOrNull { it.key.substringAfterLast('/').substringAfterLast('\\') == tail }
            ?.value
    }

    private fun JSONObject.stringList(key: String): List<String> {
        val array = optJSONArray(key) ?: return emptyList()
        val values = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            array.optString(i).takeIf { it.isNotBlank() }?.let { values += it }
        }
        return values
    }
}
