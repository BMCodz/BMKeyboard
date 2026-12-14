/*
 * BMKeyboard - small HTTP helper for sticker importers
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.stickers.net

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The two requests the Signal and Telegram importers make: read a small text
 * body, and save a file under a byte cap.
 *
 * Deliberately tiny and dependency-free. It never logs a URL: both services
 * put a secret in the address (Signal's pack key is in the path of every
 * request, Telegram's bot token is in `bot<token>`), so an exception that
 * carried the address would leak it into a crash report.
 */
object StickerHttp {

    /** A non-2xx answer. The message names the code only, never the address. */
    class Status(val code: Int) : IOException("HTTP $code")

    /** Refused before the whole body is read, so a wrong host cannot exhaust memory. */
    class TooLarge : IOException("Response is larger than the import limit")

    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 60_000

    /** A manifest, a set listing or a `getFile` answer is never bigger than this. */
    const val MAX_TEXT_BYTES = 2L * 1024 * 1024

    fun get(url: String, maxBytes: Long = MAX_TEXT_BYTES): String {
        val connection = open(url)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw Status(code)
            val declared = connection.contentLengthLong
            if (declared > maxBytes) throw TooLarge()
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                copyCapped(input, out, maxBytes)
            }
            return out.toByteArray().toString(Charsets.UTF_8)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    /** Writes the body to [file], replacing it only once the whole body arrived. */
    fun download(url: String, file: File, maxBytes: Long) {
        file.parentFile?.mkdirs()
        val part = File(file.parentFile, file.name + ".part")
        val connection = open(url)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw Status(code)
            val declared = connection.contentLengthLong
            if (declared > maxBytes) throw TooLarge()
            part.outputStream().use { output ->
                connection.inputStream.use { input -> copyCapped(input, output, maxBytes) }
            }
            if (!part.renameTo(file)) {
                file.delete()
                if (!part.renameTo(file)) throw IOException("Could not save the download")
            }
        } finally {
            part.delete()
            runCatching { connection.disconnect() }
        }
    }

    fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "*/*")
        }

    private fun copyCapped(input: java.io.InputStream, output: java.io.OutputStream, maxBytes: Long) {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n <= 0) break
            total += n
            if (total > maxBytes) throw TooLarge()
            output.write(buffer, 0, n)
        }
    }
}
