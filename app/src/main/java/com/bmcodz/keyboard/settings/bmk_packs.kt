/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Optional downloads (1.6.0, "tiny APK"): word lists for languages other than English,
 * the Chinese / Japanese converters and the iOS emoji font are not in the APK. They are
 * downloaded from this app's own GitHub repository (packs/ folder, public files, nothing
 * about the user is sent), checked against the SHA-256 in the bundled packs_index.json,
 * and kept in the app's private storage.
 *
 * Paths look like "dictionaries/de_words.txt" or "fonts/AppleColorEmoji.ttf".
 */
object Packs {
    private const val TAG = "Packs"
    const val EMOJI_FONT = "fonts/AppleColorEmoji.ttf"

    /**
     * Where packs come from: this app's own repository, and nothing else.
     *
     * The dictionaries and the emoji font live in `packs/` at the root, beside `store/`; themes,
     * sounds and stickers are not packs and keep coming from `store/` through the Store's own
     * pinned base, so nothing here moves them. The paths are the keys in assets/packs_index.json
     * ("dictionaries/ar_words.txt", "fonts/AppleColorEmoji.ttf"), so the index does not change when
     * a base does.
     */
    private const val BASE = "https://raw.githubusercontent.com/BMCodz/BMKeyboard/main/packs/"

    data class Entry(val size: Long, val sha256: String)

    @Volatile private var index: Map<String, Entry>? = null
    private val running = ConcurrentHashMap<String, Boolean>()
    /** Why the last download of a path failed, so the app can say more than "failed" (v7.44). */
    private val errors = ConcurrentHashMap<String, String>()
    private val listeners = ConcurrentHashMap<String, MutableList<(Boolean) -> Unit>>()
    private val pool = Executors.newSingleThreadExecutor { r -> Thread(r, "packs").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }

    /** Tests: download stand-in (path → bytes, or null to fail). */
    @Volatile var fetchForTest: ((String) -> ByteArray?)? = null

    fun index(context: Context): Map<String, Entry> {
        index?.let { return it }
        val map = HashMap<String, Entry>()
        try {
            val json = org.json.JSONObject(context.assets.open("packs_index.json").bufferedReader().use { it.readText() })
            for (k in json.keys()) json.getJSONObject(k).let { map[k] = Entry(it.getLong("size"), it.getString("sha256")) }
        } catch (e: Exception) { Log.w(TAG, "no pack index", e) }
        return map.also { index = it }
    }

    fun isPack(context: Context, path: String) = path in index(context)

    private fun dir(context: Context) = File(context.filesDir, "packs")
    private fun local(context: Context, path: String) = File(dir(context), path)

    /** Unit tests read packs straight from the repository (gradle sets packs.dir). */
    private fun devFile(path: String): File? =
        System.getProperty("packs.dir")?.let { File(it, path) }?.takeIf { it.isFile }

    /** The file on this phone, or null while it isn't downloaded. */
    fun file(context: Context, path: String): File? =
        local(context, path).takeIf { it.isFile && it.length() > 0 } ?: devFile(path)

    fun isAvailable(context: Context, path: String): Boolean =
        file(context, path) != null || try { context.assets.open(path).close(); true } catch (_: Exception) { false }

    /** Opens a pack (or a file still bundled in the APK); null when it needs downloading. */
    fun open(context: Context, path: String): InputStream? {
        file(context, path)?.let { return it.inputStream() }
        return try { context.assets.open(path) } catch (_: Exception) { null }
    }

    fun sizeMb(context: Context, path: String): Int = ((index(context)[path]?.size ?: 0L) / 1_000_000L).toInt().coerceAtLeast(1)

    fun isDownloading(path: String) = running[path] == true

    /** The reason the last download of [path] failed, or null if it did not fail. */
    fun lastError(path: String): String? = errors[path]

    /** True on Wi-Fi / Ethernet (no mobile data used for downloads nobody asked for). */
    fun unmetered(context: Context): Boolean = try {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    } catch (_: Exception) { false }

    /**
     * Downloads [path] in the background (once at a time) and calls [done] on the main
     * thread with the result. Already on the phone: [done](true) straight away.
     */
    fun download(
        context: Context,
        path: String,
        onProgress: ((Int) -> Unit)? = null,
        done: (Boolean) -> Unit = {}
    ) {
        val app = context.applicationContext
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        if (file(app, path) != null) { main.post { done(true) }; return }
        listeners.getOrPut(path) { java.util.Collections.synchronizedList(ArrayList()) }.add(done)
        if (running.putIfAbsent(path, true) != null) return
        pool.execute {
            val ok = try { fetch(app, path, onProgress) } catch (e: Exception) { Log.w(TAG, "download $path failed", e); false }
            running.remove(path)
            val ls = listeners.remove(path).orEmpty().toList()
            main.post { ls.forEach { it(ok) } }
        }
    }

    /** Runs the download on this thread (tests, workers). */
    fun downloadNow(context: Context, path: String): Boolean = file(context, path) != null || fetch(context.applicationContext, path)

    private fun fetch(context: Context, path: String, onProgress: ((Int) -> Unit)? = null): Boolean {
        val entry = index(context)[path] ?: run { errors[path] = "not in packs_index.json"; return false }
        val target = local(context, path)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".part")
        fetchForTest?.let { f ->
            val bytes = f(path) ?: return false
            if (sha256(bytes) != entry.sha256) return false
            tmp.writeBytes(bytes)
            return tmp.renameTo(target)
        }
        for (base in listOf(BASE)) {
            try {
                val conn = URL(base + path).openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000; conn.readTimeout = 30_000
                conn.setRequestProperty("User-Agent", "bm-keyboard")
                if (conn.responseCode != 200) {
                    errors[path] = "server answered " + conn.responseCode
                    conn.disconnect(); continue
                }
                val md = MessageDigest.getInstance("SHA-256")
                val total = conn.contentLengthLong
                var read = 0L
                var lastPct = -1
                conn.inputStream.use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            md.update(buf, 0, n); out.write(buf, 0, n)
                            read += n
                            if (onProgress != null && total > 0) {
                                val pct = ((read * 100) / total).toInt().coerceIn(0, 99)
                                if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                            }
                        }
                    }
                }
                conn.disconnect()
                if (md.digest().joinToString("") { "%02x".format(it) } == entry.sha256 && tmp.renameTo(target)) {
                    errors.remove(path)
                    return true
                }
                errors[path] = "checksum did not match"
                tmp.delete()
            } catch (e: Exception) {
                errors[path] = e.message ?: e.javaClass.simpleName
                Log.w(TAG, "$base$path", e); tmp.delete()
            }
        }
        return false
    }

    fun delete(context: Context, path: String) { local(context, path).delete(); File(dir(context), "$path.part").delete() }

    /** Size of the downloaded copy on this phone (0 when not downloaded; bundled files don't count). */
    fun localBytes(context: Context, path: String): Long = local(context, path).takeIf { it.isFile }?.length() ?: 0L

    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
}
