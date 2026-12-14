/*
 * Derived from WMKeyboard (https://github.com/wasi-master/wmkeyboard).
 * Copyright (c) 2026 Wasi Master.
 * Licensed under the MIT License; see docs/STICKER_LICENSES.md.
 */
package org.iosclone.keyboard.stickers

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * User sticker packs, persisted under `filesDir/stickers/`:
 *
 * ```
 * stickers/
 * ├── packs.json                    manifest
 * └── <packId>/<stickerId>.webp|.gif|.png|.tgs|.webm
 * ```
 *
 * Every mutator writes the manifest immediately: the settings app and the IME
 * each hold their own instance, and an unsaved edit in one would be silently
 * lost when the other reloaded. [stateToken] lets the IME notice a change
 * cheaply and call [reloadIfChanged] when its panel opens.
 *
 * The store owns the image files. Loading reconciles both directions: manifest
 * entries whose file vanished are dropped, and files or directories nothing
 * references are deleted — the recovery path for a crash between writing bytes
 * and writing the manifest.
 *
 * Formats are stored as they arrived. A `.webm` or `.tgs` this device cannot
 * decode is still written and listed; rendering and sending decide how to
 * present it later, never whether to keep it.
 */
class StickerPackStore(private var baseDir: File?) {

    private val packs = ArrayList<StickerPack>()
    private var loadedToken = 0L

    init {
        reload()
    }

    companion object {
        @Volatile
        private var shared: StickerPackStore? = null

        /**
         * The one store for this process. The IME and the settings screens run
         * in the same process and both mutate packs, so they must not hold
         * separate in-memory copies of the same file.
         */
        fun get(context: Context): StickerPackStore =
            shared ?: synchronized(this) {
                shared ?: StickerPackStore(File(context.applicationContext.filesDir, DIR_NAME)).also { shared = it }
            }

        private const val FORMAT_VERSION = 1
        const val MAX_PACKS = 50
        const val MAX_STICKERS_PER_PACK = 200

        /** Directory name under filesDir. */
        const val DIR_NAME = "stickers"

        /** Staging directories an import is still filling; skipped by reconcile. */
        private const val STAGING_PREFIX = ".staging_"

        /**
         * How old a staging directory is before reconcile takes it for one a
         * dead process left.
         */
        private const val STALE_STAGING_MS = 24L * 60 * 60 * 1000

        fun newStickerId(): String = "s" + UUID.randomUUID().toString().replace("-", "").take(8)

        /** File name for a sticker; derived, never taken from untrusted input. */
        fun fileNameFor(id: String, format: StickerFormat): String = "$id.${format.extension}"

        /** File name for a sticker described only by its MIME type. */
        fun fileNameFor(id: String, mime: String, animated: Boolean = false): String =
            fileNameFor(id, StickerFormat.fromMime(mime, animated))

        /**
         * The name an edited sticker's file takes: `s1a2b3c4.webp`, then
         * `s1a2b3c4_1.webp`, `_2`, and so on. An edit must not reuse the name,
         * because image loaders cache by path.
         */
        fun nextFileName(current: String, id: String, format: StickerFormat): String {
            val stem = current.substringBeforeLast('.', current)
            val generation = stem.removePrefix(id).let { suffix ->
                if (suffix.startsWith("_")) suffix.drop(1).toIntOrNull() ?: 0 else 0
            }
            return "${id}_${generation + 1}.${format.extension}"
        }
    }

    // ---- reading -------------------------------------------------------

    @Synchronized
    fun packs(): List<StickerPack> = packs.toList()

    @Synchronized
    fun pack(packId: String?): StickerPack? = packs.firstOrNull { it.id == packId }

    @Synchronized
    fun isEmpty(): Boolean = packs.isEmpty()

    @Synchronized
    fun totalStickers(): Int = packs.sumOf { it.stickers.size }

    /** Absolute file backing [sticker] in [packId]. */
    fun fileFor(packId: String, sticker: CustomSticker): File? =
        baseDir?.let { File(File(it, packId), sticker.fileName) }

    // ---- packs ---------------------------------------------------------

    /** Creates a pack, or returns null when [MAX_PACKS] is already reached. */
    @Synchronized
    fun createPack(name: String, now: Long = System.currentTimeMillis()): StickerPack? {
        if (packs.size >= MAX_PACKS) return null
        val pack = StickerPack(id = freePackId(now), name = uniqueName(name.trim().ifBlank { "My stickers" }), createdAt = now)
        baseDir?.let { File(it, pack.id).mkdirs() }
        packs.add(pack)
        save()
        return pack
    }

    /** Registers a pack whose directory was already filled (import path). */
    @Synchronized
    fun adoptPack(pack: StickerPack): StickerPack? {
        if (packs.size >= MAX_PACKS) return null
        val adopted = pack.copy(name = uniqueName(pack.name))
        baseDir?.let { File(it, adopted.id).mkdirs() }
        packs.add(adopted)
        save()
        return adopted
    }

    /** A pack id whose directory doesn't exist yet. */
    @Synchronized
    fun freePackId(now: Long = System.currentTimeMillis()): String {
        var candidate = "pack_$now"
        var suffix = 1
        while (packs.any { it.id == candidate } || baseDir?.let { File(it, candidate).exists() } == true) {
            candidate = "pack_${now}_${suffix++}"
        }
        return candidate
    }

    /** Directory a pack's files live in, created if needed. */
    fun packDir(packId: String): File? =
        baseDir?.let { File(it, packId).apply { mkdirs() } }

    @Synchronized
    fun renamePack(packId: String, name: String) {
        val index = packs.indexOfFirst { it.id == packId }
        if (index < 0) return
        val trimmed = name.trim().ifBlank { return }
        if (trimmed == packs[index].name) return
        packs[index] = packs[index].copy(name = uniqueName(trimmed, exceptId = packId))
        save()
    }

    @Synchronized
    fun deletePack(packId: String) {
        if (!packs.removeAll { it.id == packId }) return
        baseDir?.let { File(it, packId).deleteRecursively() }
        save()
    }

    @Synchronized
    fun reorderPacks(order: List<String>) {
        val byId = packs.associateBy { it.id }
        val reordered = order.mapNotNull { byId[it] } + packs.filter { it.id !in order }
        if (reordered.size != packs.size) return
        packs.clear()
        packs.addAll(reordered)
        save()
    }

    // ---- stickers ------------------------------------------------------

    @Synchronized
    fun addSticker(
        packId: String,
        processed: ProcessedSticker,
        name: String = "",
        keywords: List<String> = emptyList(),
        now: Long = System.currentTimeMillis(),
    ): StickerAddResult {
        val index = packs.indexOfFirst { it.id == packId }
        if (index < 0) return StickerAddResult.PackMissing
        if (packs[index].stickers.size >= MAX_STICKERS_PER_PACK) return StickerAddResult.PackFull
        val dir = packDir(packId) ?: return StickerAddResult.WriteFailed
        val id = newStickerId()
        val fileName = fileNameFor(id, processed.format)
        if (!writeAtomically(File(dir, fileName), processed.bytes)) return StickerAddResult.WriteFailed

        val sticker = CustomSticker(
            id = id,
            fileName = fileName,
            mime = processed.mime,
            name = name.trim(),
            keywords = keywords,
            animated = processed.animated,
            format = processed.format,
            aspectRatio = processed.aspectRatio,
            addedAt = now,
        )
        packs[index] = packs[index].copy(stickers = packs[index].stickers + sticker)
        save()
        return StickerAddResult.Added(sticker)
    }

    @Synchronized
    fun removeSticker(packId: String, stickerId: String) {
        val index = packs.indexOfFirst { it.id == packId }
        if (index < 0) return
        val sticker = packs[index].stickers.firstOrNull { it.id == stickerId } ?: return
        packs[index] = packs[index].copy(stickers = packs[index].stickers - sticker)
        fileFor(packId, sticker)?.delete()
        save()
    }

    @Synchronized
    fun removeStickers(packId: String, stickerIds: Set<String>): Int {
        val index = packs.indexOfFirst { it.id == packId }
        if (index < 0 || stickerIds.isEmpty()) return 0
        val (gone, kept) = packs[index].stickers.partition { it.id in stickerIds }
        if (gone.isEmpty()) return 0
        packs[index] = packs[index].copy(stickers = kept)
        for (sticker in gone) fileFor(packId, sticker)?.delete()
        save()
        return gone.size
    }

    @Synchronized
    fun updateSticker(packId: String, stickerId: String, name: String, keywords: List<String>) {
        val index = packs.indexOfFirst { it.id == packId }
        if (index < 0) return
        val stickers = packs[index].stickers.toMutableList()
        val at = stickers.indexOfFirst { it.id == stickerId }
        if (at < 0) return
        stickers[at] = stickers[at].copy(name = name.trim(), keywords = keywords)
        packs[index] = packs[index].copy(stickers = stickers)
        save()
    }

    /** Moves a sticker within its pack by [delta] positions. */
    @Synchronized
    fun reorderSticker(packId: String, stickerId: String, delta: Int) {
        val index = packs.indexOfFirst { it.id == packId }
        if (index < 0 || delta == 0) return
        val stickers = packs[index].stickers.toMutableList()
        val at = stickers.indexOfFirst { it.id == stickerId }
        if (at < 0) return
        val to = (at + delta).coerceIn(0, stickers.size - 1)
        if (to == at) return
        stickers.add(to, stickers.removeAt(at))
        packs[index] = packs[index].copy(stickers = stickers)
        save()
    }

    /** Moves [stickerId] to the end of [toPackId], carrying its file across. */
    @Synchronized
    fun moveSticker(fromPackId: String, stickerId: String, toPackId: String): Boolean {
        if (fromPackId == toPackId) return false
        val fromIndex = packs.indexOfFirst { it.id == fromPackId }
        val toIndex = packs.indexOfFirst { it.id == toPackId }
        if (fromIndex < 0 || toIndex < 0) return false
        if (packs[toIndex].stickers.size >= MAX_STICKERS_PER_PACK) return false
        val sticker = packs[fromIndex].stickers.firstOrNull { it.id == stickerId } ?: return false
        val source = fileFor(fromPackId, sticker) ?: return false
        val targetDir = packDir(toPackId) ?: return false
        val target = File(targetDir, sticker.fileName)
        val moved = runCatching {
            source.renameTo(target) || (source.copyTo(target, overwrite = true).exists() && source.delete())
        }.getOrDefault(false)
        if (!moved) return false
        packs[fromIndex] = packs[fromIndex].copy(stickers = packs[fromIndex].stickers - sticker)
        val destIndex = packs.indexOfFirst { it.id == toPackId }
        packs[destIndex] = packs[destIndex].copy(stickers = packs[destIndex].stickers + sticker)
        save()
        return true
    }

    // ---- persistence ---------------------------------------------------

    private fun manifestFile(): File? = baseDir?.let { File(it, "packs.json") }

    @Synchronized
    fun save() {
        val file = manifestFile() ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val root = JSONObject().apply {
                put("version", FORMAT_VERSION)
                put("packs", JSONArray().apply { packs.forEach { put(it.toJson()) } })
            }
            val part = File(file.parentFile, "packs.json.part")
            part.writeText(root.toString())
            if (!part.renameTo(file)) {
                file.delete()
                part.renameTo(file)
            }
        }
        loadedToken = currentToken()
    }

    /**
     * Cheap change signal: the manifest's size and mtime. The IME compares it
     * on panel open instead of re-parsing JSON on every keystroke.
     */
    fun stateToken(): Long = currentToken()

    private fun currentToken(): Long {
        val file = manifestFile() ?: return 0L
        if (!file.exists()) return 0L
        return file.length() * 31 + file.lastModified()
    }

    /** Reloads only when the manifest changed on disk. Returns true if it did. */
    @Synchronized
    fun reloadIfChanged(): Boolean {
        if (currentToken() == loadedToken) return false
        reload()
        return true
    }

    /** Points the store at [dir] and re-reads it. */
    @Synchronized
    fun attach(dir: File?) {
        if (dir?.absolutePath == baseDir?.absolutePath) return
        baseDir = dir
        reload()
    }

    @Synchronized
    fun reload() {
        packs.clear()
        loadedToken = currentToken()
        val dir = baseDir ?: return
        val file = manifestFile() ?: return
        var readable = true
        if (file.exists()) {
            readable = runCatching {
                val root = JSONObject(file.readText())
                val array = root.optJSONArray("packs") ?: JSONArray()
                val parsed = ArrayList<StickerPack>(array.length())
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let { parsed.add(it.toPack()) }
                }
                // Only adopt the batch once the whole manifest parsed, so a
                // half-read file cannot leave a half-populated store that
                // reconcile would then treat as authoritative.
                packs.addAll(parsed)
            }.isSuccess
        }
        // A manifest that exists but won't parse means we don't know what the
        // directories hold — sweeping them would destroy the user's images on
        // the strength of a bad read.
        reconcile(dir, sweepUnknown = readable)
    }

    /**
     * Makes the manifest and the files on disk agree: entries without a file
     * are dropped, files and directories nothing references are deleted.
     * Staging directories belong to an import in flight and are left alone
     * until they are a day old.
     */
    private fun reconcile(dir: File, sweepUnknown: Boolean) {
        var changed = false
        for (i in packs.indices) {
            val pack = packs[i]
            val packDir = File(dir, pack.id)
            val alive = pack.stickers
                .filter { File(packDir, it.fileName).isFile }
                .take(MAX_STICKERS_PER_PACK)
            if (alive.size != pack.stickers.size) {
                packs[i] = pack.copy(stickers = alive)
                changed = true
            }
            val referenced = alive.mapTo(HashSet()) { it.fileName }
            packDir.listFiles()?.forEach { if (it.name !in referenced) it.deleteRecursively() }
        }
        val known = packs.mapTo(HashSet()) { it.id }
        if (sweepUnknown) dir.listFiles()?.forEach { child ->
            if (!child.isDirectory) return@forEach
            if (child.name in known) return@forEach
            val staleBefore = System.currentTimeMillis() - STALE_STAGING_MS
            if (child.name.startsWith(STAGING_PREFIX) && child.lastModified() >= staleBefore) return@forEach
            child.deleteRecursively()
        }
        if (changed) save()
    }

    /** A directory an import can fill before the pack is registered. */
    fun stagingDir(): File? =
        baseDir?.let { File(it, STAGING_PREFIX + UUID.randomUUID().toString().take(8)).apply { mkdirs() } }

    private fun uniqueName(name: String, exceptId: String? = null): String {
        val taken = packs.filter { it.id != exceptId }.mapTo(HashSet()) { it.name }
        if (name !in taken) return name
        var n = 2
        while ("$name ($n)" in taken) n++
        return "$name ($n)"
    }

    // ---- JSON ----------------------------------------------------------

    private fun StickerPack.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("createdAt", createdAt)
        put("source", source)
        put("stickers", JSONArray().apply { stickers.forEach { put(it.toJson()) } })
    }

    private fun CustomSticker.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("fileName", fileName)
        put("mime", mime)
        put("format", format.name)
        put("name", name)
        put("keywords", JSONArray().apply { keywords.forEach { put(it) } })
        put("animated", animated)
        put("aspectRatio", aspectRatio.toDouble())
        put("addedAt", addedAt)
    }

    private fun JSONObject.toPack(): StickerPack {
        val stickers = ArrayList<CustomSticker>()
        optJSONArray("stickers")?.let { array ->
            for (i in 0 until array.length()) {
                array.optJSONObject(i)?.toSticker()?.let { stickers.add(it) }
            }
        }
        return StickerPack(
            id = optString("id").ifBlank { freePackId() },
            name = optString("name").ifBlank { "Stickers" },
            stickers = stickers,
            createdAt = optLong("createdAt", 0L),
            source = optString("source").take(StickerPack.MAX_SOURCE_LENGTH),
        )
    }

    private fun JSONObject.toSticker(): CustomSticker {
        val mime = optString("mime").ifBlank { "image/webp" }
        val animated = optBoolean("animated", false)
        val format = StickerFormat.fromName(optString("format").takeIf { it.isNotBlank() })
            ?: StickerFormat.fromMime(mime, animated)
        val id = optString("id").ifBlank { newStickerId() }
        val fileName = optString("fileName").ifBlank { optString("file") }.substringAfterLast('/').substringAfterLast('\\')
        val keywords = ArrayList<String>()
        (optJSONArray("keywords") ?: optJSONArray("emojis"))?.let { array ->
            for (i in 0 until array.length()) array.optString(i).takeIf { it.isNotBlank() }?.let { keywords.add(it) }
        }
        return CustomSticker(
            id = id,
            fileName = fileName.ifBlank { fileNameFor(id, format) },
            mime = mime,
            name = optString("name"),
            keywords = keywords,
            animated = animated || format.animated,
            format = format,
            aspectRatio = optDouble("aspectRatio", 1.0).toFloat().takeIf { it > 0f } ?: 1f,
            addedAt = optLong("addedAt", 0L),
        )
    }

    private fun writeAtomically(target: File, bytes: ByteArray): Boolean = runCatching {
        val part = File(target.parentFile, target.name + ".part")
        part.writeBytes(bytes)
        if (part.renameTo(target)) return@runCatching true
        target.delete()
        if (part.renameTo(target)) return@runCatching true
        part.delete()
        false
    }.getOrDefault(false)
}
