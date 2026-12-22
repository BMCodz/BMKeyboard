/*
 * BM Keyboard - sticker pack store
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * The user's sticker packs, kept under `filesDir/stickers/`:
 *
 * ```
 * stickers/
 * ├── packs.json                    manifest
 * └── <packId>/<stickerId>.webp|.gif|.png|.tgs|.webm
 * ```
 *
 * Every change writes the manifest at once. The settings screens and the keyboard each hold their
 * own reference to this store, and an edit left only in memory would be lost the moment the other
 * side reloaded. [stateToken] is how the keyboard notices a change cheaply, by comparing it when
 * the panel opens rather than re-reading JSON on every keystroke.
 *
 * The store owns the image files, and loading makes the two agree in both directions: a manifest
 * entry whose file has gone is dropped, and a file or folder nothing mentions is deleted. That is
 * also the recovery path for a crash between writing the bytes and writing the manifest.
 *
 * Formats are kept as they arrived. A `.webm` or `.tgs` this device cannot draw is still written and
 * still listed; drawing and sending decide how to show it, never whether to keep it.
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
         * The store for this process. The keyboard and the settings screens run in one process and
         * both change packs, so they must not hold separate in-memory copies of one file.
         */
        fun get(context: Context): StickerPackStore =
            shared ?: synchronized(this) {
                shared ?: StickerPackStore(File(context.applicationContext.filesDir, DIR_NAME))
                    .also { shared = it }
            }

        private const val FORMAT_VERSION = 1
        const val MAX_PACKS = 50
        const val MAX_STICKERS_PER_PACK = 200

        /** Folder name under filesDir. */
        const val DIR_NAME = "stickers"

        /** Prefix of a folder an import is still filling; loading leaves those alone. */
        private const val STAGING_PREFIX = ".staging_"

        /** How old such a folder has to be before it is taken for one a dead process left behind. */
        private const val STALE_STAGING_MS = 24L * 60 * 60 * 1000

        fun newStickerId(): String = "s" + UUID.randomUUID().toString().replace("-", "").take(8)

        /** The file name for a sticker: derived here, never taken from anything imported. */
        fun fileNameFor(id: String, format: StickerFormat): String = "$id.${format.extension}"

        /** The file name for a sticker known only by its MIME type. */
        fun fileNameFor(id: String, mime: String, animated: Boolean = false): String =
            fileNameFor(id, StickerFormat.fromMime(mime, animated))

        /**
         * The file name an edited sticker takes: `s1a2b3c4.webp`, then `s1a2b3c4_1.webp`, `_2`, and
         * so on. An edit never reuses the old name, because image loaders cache by path.
         */
        fun nextFileName(current: String, id: String, format: StickerFormat): String {
            val stem = current.substringBeforeLast('.', current)
            val suffix = stem.removePrefix(id)
            val generation = if (suffix.startsWith("_")) suffix.drop(1).toIntOrNull() ?: 0 else 0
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

    /** The file holding [sticker] in [packId]. */
    fun fileFor(packId: String, sticker: CustomSticker): File? =
        baseDir?.let { File(File(it, packId), sticker.fileName) }

    // ---- packs ---------------------------------------------------------

    /** Creates a pack, or returns null once [MAX_PACKS] is reached. */
    @Synchronized
    fun createPack(name: String, now: Long = System.currentTimeMillis()): StickerPack? {
        if (packs.size >= MAX_PACKS) return null
        val pack = StickerPack(
            id = freePackId(now),
            name = uniqueName(name.trim().ifBlank { "My stickers" }),
            createdAt = now,
        )
        baseDir?.let { File(it, pack.id).mkdirs() }
        packs.add(pack)
        save()
        return pack
    }

    /** Registers a pack whose folder has already been filled, which is how imports arrive. */
    @Synchronized
    fun adoptPack(pack: StickerPack): StickerPack? {
        if (packs.size >= MAX_PACKS) return null
        val adopted = pack.copy(name = uniqueName(pack.name))
        baseDir?.let { File(it, adopted.id).mkdirs() }
        packs.add(adopted)
        save()
        return adopted
    }

    /** A pack id whose folder does not exist yet. */
    @Synchronized
    fun freePackId(now: Long = System.currentTimeMillis()): String {
        var candidate = "pack_$now"
        var suffix = 1
        while (packs.any { it.id == candidate } || baseDir?.let { File(it, candidate).exists() } == true) {
            candidate = "pack_${now}_$suffix"
            suffix++
        }
        return candidate
    }

    /** The sound that belongs to [sticker], or null when it has none or the file is gone. */
    fun soundFileFor(packId: String, sticker: CustomSticker): File? {
        if (sticker.soundFile.isBlank()) return null
        val dir = baseDir ?: return null
        val file = File(File(dir, packId), sticker.soundFile)
        return if (file.isFile) file else null
    }

    /** The folder a pack's files live in, created if it is not there. */
    fun packDir(packId: String): File? = baseDir?.let { File(it, packId).apply { mkdirs() } }

    @Synchronized
    fun renamePack(packId: String, name: String) {
        val index = packs.indexOfFirst { it.id == packId }
        if (index < 0) return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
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
        val listed = order.mapNotNull { byId[it] }
        val rest = packs.filter { it.id !in order }
        if (listed.size + rest.size != packs.size) return
        packs.clear()
        packs.addAll(listed)
        packs.addAll(rest)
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
        soundFileFor(packId, sticker)?.delete()
        save()
    }

    @Synchronized
    fun removeStickers(packId: String, stickerIds: Set<String>): Int {
        val index = packs.indexOfFirst { it.id == packId }
        if (index < 0 || stickerIds.isEmpty()) return 0
        val doomed = packs[index].stickers.filter { it.id in stickerIds }
        if (doomed.isEmpty()) return 0
        val remaining = packs[index].stickers.filter { it.id !in stickerIds }
        packs[index] = packs[index].copy(stickers = remaining)
        for (sticker in doomed) fileFor(packId, sticker)?.delete()
        save()
        return doomed.size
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

    /** Moves a sticker within its pack by [delta] places. */
    @Synchronized
    fun reorderSticker(packId: String, stickerId: String, delta: Int) {
        val index = packs.indexOfFirst { it.id == packId }
        if (index < 0 || delta == 0) return
        val stickers = packs[index].stickers.toMutableList()
        val at = stickers.indexOfFirst { it.id == stickerId }
        if (at < 0) return
        val to = (at + delta).coerceIn(0, stickers.size - 1)
        if (to == at) return
        val moved = stickers.removeAt(at)
        stickers.add(to, moved)
        packs[index] = packs[index].copy(stickers = stickers)
        save()
    }

    /** Moves [stickerId] to the end of [toPackId], taking its file with it. */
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

        val carried = runCatching {
            source.renameTo(target) || (source.copyTo(target, overwrite = true).exists() && source.delete())
        }.getOrDefault(false)
        if (!carried) return false

        packs[fromIndex] = packs[fromIndex].copy(stickers = packs[fromIndex].stickers - sticker)
        // Look the destination up again: nothing guarantees the two indexes stayed apart.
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
     * A cheap change signal: the manifest's size and modification time. The keyboard compares it
     * when the panel opens instead of parsing JSON on every keystroke.
     */
    fun stateToken(): Long = currentToken()

    private fun currentToken(): Long {
        val file = manifestFile() ?: return 0L
        if (!file.exists()) return 0L
        return file.length() * 31 + file.lastModified()
    }

    /** Re-reads the store only when the manifest changed on disk. True when it did. */
    @Synchronized
    fun reloadIfChanged(): Boolean {
        if (currentToken() == loadedToken) return false
        reload()
        return true
    }

    /** Points the store at [dir] and reads it again. */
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

        var trustworthy = true
        if (file.exists()) {
            trustworthy = runCatching {
                val array = JSONObject(file.readText()).optJSONArray("packs") ?: JSONArray()
                val parsed = ArrayList<StickerPack>(array.length())
                for (i in 0 until array.length()) {
                    val entry = array.optJSONObject(i) ?: continue
                    parsed.add(entry.toPack())
                }
                // Take the batch only once the whole manifest has parsed: a half-read file must not
                // leave a half-filled store that the sweep below would then trust.
                packs.addAll(parsed)
            }.isSuccess
        }
        // A manifest that exists but will not parse leaves no idea of what the folders hold, and
        // sweeping on a bad read would throw the user's pictures away.
        reconcile(dir, sweepUnknown = trustworthy)
    }

    /**
     * Makes the manifest and the disk agree: entries with no file are dropped, files and folders
     * nothing mentions are deleted. A staging folder belongs to an import in flight and is left
     * alone until it is a day old.
     */
    private fun reconcile(dir: File, sweepUnknown: Boolean) {
        var changed = false

        for (i in packs.indices) {
            val pack = packs[i]
            val folder = File(dir, pack.id)
            val alive = pack.stickers
                .filter { File(folder, it.fileName).isFile }
                .take(MAX_STICKERS_PER_PACK)
            if (alive.size != pack.stickers.size) {
                packs[i] = pack.copy(stickers = alive)
                changed = true
            }
            val referenced = alive.mapTo(HashSet()) { it.fileName }
            folder.listFiles()?.forEach { child ->
                if (child.name !in referenced) child.deleteRecursively()
            }
        }

        if (sweepUnknown) {
            val known = packs.mapTo(HashSet()) { it.id }
            val staleBefore = System.currentTimeMillis() - STALE_STAGING_MS
            dir.listFiles()?.forEach { child ->
                if (!child.isDirectory) return@forEach
                if (child.name in known) return@forEach
                val young = child.name.startsWith(STAGING_PREFIX) && child.lastModified() >= staleBefore
                if (young) return@forEach
                child.deleteRecursively()
            }
        }

        if (changed) save()
    }

    /** A folder an import can fill before its pack is registered. */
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
        if (soundFile.isNotBlank()) put("sound", soundFile)
    }

    private fun JSONObject.toPack(): StickerPack {
        val stickers = ArrayList<CustomSticker>()
        optJSONArray("stickers")?.let { array ->
            for (i in 0 until array.length()) {
                val entry = array.optJSONObject(i) ?: continue
                entry.toSticker()?.let { stickers.add(it) }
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

        // A file name is a name, never a path: take its last part whatever the manifest said.
        val declared = optString("fileName").ifBlank { optString("file") }
        val fileName = declared.substringAfterLast('/').substringAfterLast('\\')

        val keywords = ArrayList<String>()
        val list = optJSONArray("keywords") ?: optJSONArray("emojis")
        if (list != null) {
            for (i in 0 until list.length()) {
                val word = list.optString(i)
                if (word.isNotBlank()) keywords.add(word)
            }
        }

        val ratio = optDouble("aspectRatio", 1.0).toFloat()
        return CustomSticker(
            id = id,
            fileName = fileName.ifBlank { fileNameFor(id, format) },
            mime = mime,
            name = optString("name"),
            keywords = keywords,
            animated = animated || format.animated,
            format = format,
            aspectRatio = if (ratio > 0f) ratio else 1f,
            addedAt = optLong("addedAt", 0L),
            // A sound is a file name in the pack's own folder, never a path (v7.85).
            soundFile = optString("sound").substringAfterLast('/').substringAfterLast('\\'),
        )
    }

    /** Writes [bytes] to [target] through a temporary file, so a reader never sees half of one. */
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
