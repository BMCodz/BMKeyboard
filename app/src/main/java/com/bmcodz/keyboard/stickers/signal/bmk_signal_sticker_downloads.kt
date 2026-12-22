/*
 * BM Keyboard - Signal sticker downloads
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.signal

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
 * Fetches Signal sticker packs.
 *
 * A pack sits on Signal's sticker service as `stickers/<pack id>/manifest.proto` and
 * `stickers/<pack id>/full/<sticker id>`, each encrypted under the pack key (see
 * [SignalStickerCrypto]). Nothing is asked of Signal's own service and no account is involved: it
 * is the same anonymous fetch a Signal client makes when someone opens a pack link.
 *
 * Decrypted stickers wait under `cacheDir/signal_stickers/<pack id>/`, so a pack preview and the
 * import that follows it download each picture once. It is a cache like any other: [trimCache]
 * keeps it in bounds and the system may clear it whenever it likes.
 *
 * No address is ever logged. The pack key is part of the path, so it is in every request; only a
 * status code is ever put into a message.
 */
object SignalStickerDownloads {

    sealed interface ManifestOutcome {
        data class Ok(val manifest: SignalPackManifest) : ManifestOutcome

        /** The service has no such pack: a mistyped id, or one that was taken down. */
        data object NotFound : ManifestOutcome

        /** The pack is there and the key does not open it. */
        data object BadKey : ManifestOutcome

        data class Failed(val error: Throwable) : ManifestOutcome
    }

    /** What [import] is doing, for the progress line. */
    enum class Phase { DOWNLOADING, ADDING }

    private const val CACHE_DIR = "signal_stickers"
    private const val MAX_MANIFEST_BYTES = 1L * 1024 * 1024
    private const val MAX_STICKER_BYTES = 3L * 1024 * 1024
    private const val MAX_CACHE_BYTES = 32L * 1024 * 1024
    private const val PARALLEL_DOWNLOADS = 4
    private const val HTTP_FORBIDDEN = 403
    private const val HTTP_NOT_FOUND = 404

    /** The service that serves the same objects under a certificate Android trusts. */
    private var baseUrl = "https://cdn-ca.signal.org"

    /** Test seam for a local server; no production address includes it. */
    internal fun useBaseUrlForTesting(url: String) {
        baseUrl = url.trimEnd('/')
    }

    fun manifestUrl(packId: String): String = "$baseUrl/stickers/$packId/manifest.proto"

    fun stickerUrl(packId: String, stickerId: Int): String = "$baseUrl/stickers/$packId/full/$stickerId"

    /** Downloads the manifest of [packId] and opens it. Blocking. */
    fun manifest(packId: String, packKey: String, cacheDir: File): ManifestOutcome {
        val id = SignalStickerCrypto.packIdOrNull(packId) ?: return ManifestOutcome.NotFound
        val temp = File(packDir(cacheDir, id), "manifest.enc")
        try {
            StickerHttp.download(manifestUrl(id), temp, maxBytes = MAX_MANIFEST_BYTES)
            val plain = SignalStickerCrypto.decrypt(temp.readBytes(), packKey) ?: return ManifestOutcome.BadKey
            val parsed = SignalPackManifest.parse(plain) ?: return ManifestOutcome.BadKey
            return ManifestOutcome.Ok(parsed)
        } catch (e: StickerHttp.Status) {
            // Object storage behind a cache: it answers a key it does not hold with 403 about as
            // often as with 404.
            val gone = e.code == HTTP_FORBIDDEN || e.code == HTTP_NOT_FOUND
            return if (gone) ManifestOutcome.NotFound else ManifestOutcome.Failed(e)
        } catch (e: IOException) {
            return ManifestOutcome.Failed(e)
        } finally {
            temp.delete()
        }
    }

    /**
     * One sticker of [packId], decrypted, from the cache when it is there and from the network when
     * it is not. Blocking. Throws [IOException] when the network is what failed, and returns null
     * when the sticker arrived but would not open.
     */
    @Throws(IOException::class)
    fun sticker(packId: String, packKey: String, stickerId: Int, cacheDir: File): File? {
        val id = SignalStickerCrypto.packIdOrNull(packId) ?: return null
        val dir = packDir(cacheDir, id)

        val cached = File(dir, stickerId.toString())
        if (cached.isFile && cached.length() > 0) {
            cached.setLastModified(System.currentTimeMillis())
            return cached
        }

        // Named per request as well as per sticker: the preview grid and an import can want the
        // same picture at the same moment.
        val tag = "$stickerId.${System.nanoTime()}"
        val encrypted = File(dir, "$tag.enc")
        val part = File(dir, "$tag.part")
        try {
            StickerHttp.download(stickerUrl(id, stickerId), encrypted, maxBytes = MAX_STICKER_BYTES)
            val plain = SignalStickerCrypto.decrypt(encrypted.readBytes(), packKey) ?: return null
            part.writeBytes(plain)
            val placed = part.renameTo(cached) || cached.isFile
            return if (placed) cached else null
        } finally {
            encrypted.delete()
            part.delete()
        }
    }

    /**
     * Downloads every sticker [manifest] lists and registers them with [store] as one pack. [only],
     * when given, names the sticker ids the user ticked in the preview; the rest are neither
     * fetched nor converted.
     *
     * Throws [IOException] when not one sticker could be fetched and the network is why, so the
     * screen can say that instead of reporting an empty pack.
     */
    @Throws(IOException::class)
    suspend fun import(
        store: StickerPackStore,
        packId: String,
        packKey: String,
        manifest: SignalPackManifest,
        defaultName: String,
        cacheDir: File,
        only: Set<Int>? = null,
        onProgress: (phase: Phase, done: Int, total: Int) -> Unit,
    ): StickerImportResult = withContext(Dispatchers.IO) {
        val wanted = manifest.stickers.filter { only == null || it.id in only }
        val total = minOf(wanted.size, StickerPackStore.MAX_STICKERS_PER_PACK)
        val files = fetchAll(packId, packKey, wanted, cacheDir) { done ->
            onProgress(Phase.DOWNLOADING, done, total)
        }
        ensureActive()

        val incoming = wanted.map { sticker ->
            StickerPackAdoption.Incoming(
                label = sticker.label(),
                keywords = listOfNotNull(sticker.emoji.takeIf { it.isNotBlank() }),
                read = { files[sticker.id]?.takeIf { it.isFile }?.readBytes() },
            )
        }
        StickerPackAdoption.adopt(
            store = store,
            name = manifest.title.ifBlank { defaultName },
            incoming = incoming,
            source = StickerPack.signalSource(packId),
        )
    }

    private suspend fun fetchAll(
        packId: String,
        packKey: String,
        wanted: List<SignalSticker>,
        cacheDir: File,
        onDone: (Int) -> Unit,
    ): Map<Int, File> = coroutineScope {
        val gate = Semaphore(PARALLEL_DOWNLOADS)
        val finished = AtomicInteger(0)
        val networkFailure = AtomicReference<IOException?>(null)
        onDone(0)

        val jobs = wanted.take(StickerPackStore.MAX_STICKERS_PER_PACK).map { item ->
            async {
                gate.withPermit {
                    ensureActive()
                    val file = try {
                        sticker(packId, packKey, item.id, cacheDir)
                    } catch (e: IOException) {
                        networkFailure.set(e)
                        null
                    }
                    onDone(finished.incrementAndGet())
                    if (file == null) null else item.id to file
                }
            }
        }

        val fetched = jobs.awaitAll().filterNotNull().toMap()
        if (fetched.isEmpty()) networkFailure.get()?.let { throw it }
        fetched
    }

    /** How a repair note names a sticker that has no name of its own: its emoji and its number. */
    private fun SignalSticker.label(): String = "$emoji #$id".trim()

    private fun packDir(cacheDir: File, packId: String): File =
        File(File(cacheDir, CACHE_DIR), packId).apply { mkdirs() }

    /** Drops the least recently used cached stickers once the cache has passed its cap. */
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
