package org.iosclone.keyboard.store

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Bounded, origin-pinned HTTP for the store's font and sound downloads.
 *
 * Rules, all enforced here so no caller can skip them:
 *  - every request, including every redirect hop, must be https on the pinned
 *    store host and port and inside the store repo path (BMKStoreGuard);
 *  - redirects are followed by hand, at most three;
 *  - a declared Content-Length over the cap is refused before reading;
 *  - a body that grows past the cap is aborted mid-stream;
 *  - nothing is written until the whole body is inside the cap.
 */
internal object BMKStoreHttp {

    private const val CONNECT_TIMEOUT_MS = 15000
    private const val READ_TIMEOUT_MS = 25000
    private const val USER_AGENT = "BMKeyboard-Store"

    fun text(url: String, maxBytes: Long = BMKStoreGuard.MAX_JSON_BYTES): String =
        String(bytes(url, maxBytes), Charsets.UTF_8)

    fun bytes(url: String, maxBytes: Long): ByteArray {
        var current = url
        var hop = 0
        while (true) {
            if (!BMKStoreGuard.isTrustedUrl(current)) {
                throw IOException("blocked URL outside the store origin: $current")
            }
            val conn = open(current)
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IOException("HTTP $code without a Location header")
                    if (hop >= BMKStoreGuard.MAX_REDIRECTS) throw IOException("too many redirects for $url")
                    val next = URI(current).resolve(location).toString()
                    // Checked before the next request is made, not after.
                    if (!BMKStoreGuard.isTrustedUrl(next)) {
                        throw IOException("refused off-origin redirect to $next")
                    }
                    current = next
                    hop++
                    continue
                }
                if (code !in 200..299) throw IOException("HTTP $code for $current")
                val declared = conn.getHeaderField("Content-Length")?.trim()?.toLongOrNull()
                if (declared != null && declared > maxBytes) {
                    throw IOException("refusing $declared bytes, cap is $maxBytes: $current")
                }
                return readBounded(conn.inputStream, maxBytes, current)
            } finally {
                conn.disconnect()
            }
        }
    }

    fun writeTo(file: File, body: ByteArray) {
        file.parentFile?.mkdirs()
        file.writeBytes(body)
    }

    private fun readBounded(input: InputStream, maxBytes: Long, url: String): ByteArray {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0L
        input.use { stream ->
            while (true) {
                val read = stream.read(chunk)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw IOException("download passed the $maxBytes byte cap: $url")
                out.write(chunk, 0, read)
            }
        }
        return out.toByteArray()
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", USER_AGENT)
        }
}
