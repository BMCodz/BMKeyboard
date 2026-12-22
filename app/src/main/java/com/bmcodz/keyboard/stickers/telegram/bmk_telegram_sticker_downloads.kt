/*
 * BM Keyboard - Telegram sticker downloads
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.telegram

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import com.bmcodz.keyboard.stickers.StickerImportResult
import com.bmcodz.keyboard.stickers.StickerPack
import com.bmcodz.keyboard.stickers.StickerPackAdoption
import com.bmcodz.keyboard.stickers.StickerPackStore
import com.bmcodz.keyboard.stickers.net.StickerHttp
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Fetches Telegram sticker sets through the Bot API.
 *
 * Telegram keeps its stickers behind its own protocol. The one door that opens without signing in
 * to a Telegram account is a bot's: `getStickerSet` lists a set, `getFile` turns one sticker into a
 * path, and the file is read from under the bot's file root. A bot is free and takes a minute with
 * @BotFather, and the token is the user's own, so the requests are theirs too.
 *
 * The token is part of every address. It is never logged, never put in a message and never shown
 * unmasked: [StickerHttp] reports a status code and nothing else.
 *
 * Downloaded files wait under `cacheDir/telegram_stickers/<set>/`, named by the file's unique id,
 * so a preview and the import after it fetch each file once. [trimCache] keeps it in bounds.
 */
object TelegramStickerDownloads {

    sealed interface SetOutcome {
        data class Ok(val set: TelegramStickerSet) : SetOutcome

        /** Telegram has no set by that name. */
        data object NotFound : SetOutcome

        /** Telegram refused the token: mistyped, or revoked in @BotFather. */
        data object BadToken : SetOutcome

        data class Failed(val error: Throwable) : SetOutcome
    }

    /** What [import] is doing, for the progress line. */
    enum class Phase { DOWNLOADING, ADDING }

    private const val CACHE_DIR = "telegram_stickers"
    private const val MAX_STICKER_BYTES = 3L * 1024 * 1024
    private const val MAX_CACHE_BYTES = 32L * 1024 * 1024
    private const val PARALLEL_DOWNLOADS = 4
    private const val HTTP_BAD_REQUEST = 400
    private const val HTTP_UNAUTHORIZED = 401
    private const val HTTP_NOT_FOUND = 404
    private const val HTTP_TOO_MANY_REQUESTS = 429
    private const val MAX_ATTEMPTS = 3

    private var baseUrl = "https://api.telegram.org"

    /** Test seam for a local server; no production address includes it. */
    internal fun useBaseUrlForTesting(url: String) {
        baseUrl = url.trimEnd('/')
    }

    /** The address the confirmation screen names: where requests go. Carries no token. */
    fun hostUrl(): String = baseUrl

    private fun setUrl(token: String, name: String): String =
        "$baseUrl/bot$token/getStickerSet?name=${StickerHttp.encode(name)}"

    private fun fileInfoUrl(token: String, fileId: String): String =
        "$baseUrl/bot$token/getFile?file_id=${StickerHttp.encode(fileId)}"

    private fun fileUrl(token: String, path: String): String = "$baseUrl/file/bot$token/$path"

    /** Asks Telegram for the set called [name]. Blocking. */
    fun stickerSet(token: String, name: String): SetOutcome {
        val key = TelegramStickerSet.tokenOrNull(token) ?: return SetOutcome.BadToken
        if (!TelegramStickerSet.isSetName(name)) return SetOutcome.NotFound
        try {
            val body = withRetries { StickerHttp.get(setUrl(key, name)) }
            val parsed = TelegramStickerSet.parse(body) ?: return SetOutcome.NotFound
            return SetOutcome.Ok(parsed)
        } catch (e: StickerHttp.Status) {
            // A set Telegram does not have comes back as 400 (STICKERSET_INVALID); a refused token
            // as 401, and a token not even shaped like one as 404.
            return when (e.code) {
                HTTP_BAD_REQUEST -> SetOutcome.NotFound
                HTTP_UNAUTHORIZED, HTTP_NOT_FOUND -> SetOutcome.BadToken
                else -> SetOutcome.Failed(e)
            }
        } catch (e: IOException) {
            return SetOutcome.Failed(e)
        }
    }

    /** One sticker of [setName], from the cache or the network. Blocking. */
    @Throws(IOException::class)
    fun sticker(token: String, setName: String, sticker: TelegramSticker, cacheDir: File): File? =
        file(token, setName, sticker.fileId, sticker.uniqueId, cacheDir)

    /** The small still Telegram made of [sticker], or null when it made none. Blocking. */
    @Throws(IOException::class)
    fun thumbnail(token: String, setName: String, sticker: TelegramSticker, cacheDir: File): File? {
        if (sticker.thumbId.isBlank() || sticker.thumbUniqueId.isBlank()) return null
        return file(token, setName, sticker.thumbId, "thumb_${sticker.thumbUniqueId}", cacheDir)
    }

    /**
     * The file behind [fileId], cached under [cacheName]. Throws [IOException] when the network is
     * what failed, and returns null when Telegram gave no path for it.
     */
    @Throws(IOException::class)
    private fun file(token: String, setName: String, fileId: String, cacheName: String, cacheDir: File): File? {
        val key = TelegramStickerSet.tokenOrNull(token) ?: return null
        val dir = setDir(cacheDir, setName) ?: return null

        val cached = File(dir, cacheName)
        if (cached.isFile && cached.length() > 0) {
            cached.setLastModified(System.currentTimeMillis())
            return cached
        }

        val info = withRetries { StickerHttp.get(fileInfoUrl(key, fileId)) }
        val path = TelegramStickerSet.filePath(info) ?: return null

        // Named per request: the preview grid and an import can want the same file at once.
        val part = File(dir, "$cacheName.${System.nanoTime()}.part")
        try {
            withRetries {
                StickerHttp.download(fileUrl(key, path), part, maxBytes = MAX_STICKER_BYTES)
            }
            val placed = part.renameTo(cached) || cached.isFile
            return if (placed) cached else null
        } finally {
            part.delete()
        }
    }

    /**
     * Downloads every sticker of [set] and registers them with [store] as one pack. [only], when
     * given, names the [TelegramSticker.uniqueId]s the user ticked in the preview; the rest are
     * neither fetched nor converted.
     *
     * Throws [IOException] when not one sticker could be fetched and the network is why.
     */
    @Throws(IOException::class)
    suspend fun import(
        store: StickerPackStore,
        token: String,
        set: TelegramStickerSet,
        defaultName: String,
        cacheDir: File,
        only: Set<String>? = null,
        onProgress: (phase: Phase, done: Int, total: Int) -> Unit,
    ): StickerImportResult = withContext(Dispatchers.IO) {
        // Numbered before the cut, so a repair note names a sticker by its place in the set the
        // user was looking at.
        val numbered = set.stickers.withIndex().filter { only == null || it.value.uniqueId in only }
        val wanted = numbered.map { it.value }
        val total = minOf(wanted.size, StickerPackStore.MAX_STICKERS_PER_PACK)
        val files = fetchAll(token, set.name, wanted, cacheDir) { done ->
            onProgress(Phase.DOWNLOADING, done, total)
        }
        ensureActive()

        val incoming = numbered.map { (index, item) ->
            StickerPackAdoption.Incoming(
                label = "${item.emoji} #${index + 1}".trim(),
                keywords = listOfNotNull(item.emoji.takeIf { it.isNotBlank() }),
                read = { files[item.uniqueId]?.takeIf { it.isFile }?.readBytes() },
            )
        }
        StickerPackAdoption.adopt(
            store = store,
            name = set.title.ifBlank { defaultName },
            incoming = incoming,
            source = StickerPack.telegramSource(set.name),
        )
    }

    private suspend fun fetchAll(
        token: String,
        setName: String,
        wanted: List<TelegramSticker>,
        cacheDir: File,
        onDone: (Int) -> Unit,
    ): Map<String, File> = coroutineScope {
        val gate = Semaphore(PARALLEL_DOWNLOADS)
        val finished = AtomicInteger(0)
        val networkFailure = AtomicReference<IOException?>(null)
        onDone(0)

        val jobs = wanted.take(StickerPackStore.MAX_STICKERS_PER_PACK).map { item ->
            async {
                gate.withPermit {
                    ensureActive()
                    val file = try {
                        sticker(token, setName, item, cacheDir)
                    } catch (e: IOException) {
                        networkFailure.set(e)
                        null
                    }
                    onDone(finished.incrementAndGet())
                    if (file == null) null else item.uniqueId to file
                }
            }
        }

        val fetched = jobs.awaitAll().filterNotNull().toMap()
        if (fetched.isEmpty()) networkFailure.get()?.let { throw it }
        fetched
    }

    /**
     * Runs [block], trying again on the two answers Telegram means as "later" rather than "no": a
     * rate limit, and a fault on its side.
     */
    private fun <T> withRetries(block: () -> T): T {
        var attempt = 1
        while (true) {
            try {
                return block()
            } catch (e: StickerHttp.Status) {
                val worthRetrying = e.code == HTTP_TOO_MANY_REQUESTS || e.code >= 500
                if (!worthRetrying || attempt >= MAX_ATTEMPTS) throw e
                Thread.sleep(500L * attempt)
                attempt++
            }
        }
    }

    private fun setDir(cacheDir: File, setName: String): File? {
        if (!TelegramStickerSet.isSetName(setName)) return null
        return File(File(cacheDir, CACHE_DIR), setName.lowercase()).apply { mkdirs() }
    }

    /** Drops the least recently used cached files once the cache has passed its cap. */
    fun trimCache(cacheDir: File) {
        val files = File(cacheDir, CACHE_DIR).walkTopDown().filter { it.isFile }.toList()
        var total = files.sumOf { it.length() }
        if (total <= MAX_CACHE_BYTES) return
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= MAX_CACHE_BYTES) break
            total -= file.length()
            file.delete()
        }
    }
}
