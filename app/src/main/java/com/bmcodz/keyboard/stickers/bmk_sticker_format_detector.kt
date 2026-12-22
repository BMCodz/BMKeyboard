/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.stickers

import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

/**
 * Format sniffing for sticker bytes.
 *
 * Pure JVM code: no android.graphics, no decoder, no allocation proportional
 * to the file. It answers only "what is this?", which is the question the
 * store must answer before it decides whether to re-encode a still or keep an
 * animation whole.
 */
object StickerFormatDetector {

    private val PNG_MAGIC = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    )

    /** Lottie files are small; this is only enough to see the JSON prefix. */
    private const val TGS_PROBE_BYTES = 64 * 1024

    fun detect(bytes: ByteArray): StickerFormat = when {
        isApng(bytes) -> StickerFormat.APNG
        isPng(bytes) -> StickerFormat.PNG
        isJpeg(bytes) -> StickerFormat.JPEG
        isGif(bytes) -> StickerFormat.GIF
        isAnimatedWebp(bytes) -> StickerFormat.ANIMATED_WEBP
        isWebp(bytes) -> StickerFormat.WEBP
        isTgs(bytes) -> StickerFormat.TGS
        isWebm(bytes) -> StickerFormat.WEBM
        else -> StickerFormat.UNKNOWN
    }

    fun isAnimated(format: StickerFormat): Boolean = format.animated

    fun isPng(bytes: ByteArray): Boolean =
        bytes.size >= PNG_MAGIC.size && PNG_MAGIC.indices.all { bytes[it] == PNG_MAGIC[it] }

    /**
     * PNG with an `acTL` chunk declaring more than one frame.
     *
     * The chunk has to come before the first `IDAT`; a PNG that reaches its
     * pixels without one is a still.
     */
    fun isApng(bytes: ByteArray): Boolean {
        if (!isPng(bytes)) return false
        var at = PNG_MAGIC.size
        while (at + 8 <= bytes.size) {
            val length = bytes.i32At(at)
            if (length < 0) return false
            val type = String(bytes, at + 4, 4, Charsets.US_ASCII)
            if (type == "IDAT" || type == "IEND") return false
            if (type == "acTL") {
                if (at + 8 + 4 > bytes.size) return false
                return bytes.i32At(at + 8) > 1
            }
            at += 8 + length + 4
            if (at < 0) return false
        }
        return false
    }

    fun isJpeg(bytes: ByteArray): Boolean =
        bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()

    fun isGif(bytes: ByteArray): Boolean =
        bytes.size >= 6 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == '8'.code.toByte() &&
            (bytes[4] == '9'.code.toByte() || bytes[4] == '7'.code.toByte()) &&
            bytes[5] == 'a'.code.toByte()

    fun isWebp(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val riff = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte()
        val webp = bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        return riff && webp
    }

    /** RIFF/WEBP with a VP8X chunk whose animation flag (0x02) is set. */
    fun isAnimatedWebp(bytes: ByteArray): Boolean {
        if (bytes.size < 21 || !isWebp(bytes)) return false
        val vp8x = bytes[12] == 'V'.code.toByte() && bytes[13] == 'P'.code.toByte() &&
            bytes[14] == '8'.code.toByte() && bytes[15] == 'X'.code.toByte()
        return vp8x && (bytes[20].toInt() and 0x02) != 0
    }

    /**
     * Gzipped Lottie JSON, i.e. a Telegram `.tgs`.
     *
     * Gzip is also the wrapper of ordinary compressed files, so the magic is
     * only the start; the decompressed prefix has to look like Lottie JSON.
     * The probe stops after [TGS_PROBE_BYTES] and never throws for a truncated
     * or non-compressed file.
     */
    fun isTgs(bytes: ByteArray): Boolean {
        if (bytes.size < 2 || bytes[0] != 0x1F.toByte() || bytes[1] != 0x8B.toByte()) return false
        return runCatching {
            val out = StringBuilder()
            GZIPInputStream(ByteArrayInputStream(bytes)).use { input ->
                val buffer = ByteArray(4096)
                while (out.length < TGS_PROBE_BYTES) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    out.append(String(buffer, 0, n, Charsets.UTF_8))
                }
            }
            tgsLooksLikeLottie(out.toString())
        }.getOrDefault(false)
    }

    private fun tgsLooksLikeLottie(text: String): Boolean {
        val trimmed = text.trimStart()
        if (!trimmed.startsWith("{")) return false
        return trimmed.contains("\"layers\"") || trimmed.contains("\"v\"")
    }

    /** EBML header: Matroska/WebM. */
    fun isWebm(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() &&
            bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte()

    private fun ByteArray.i32At(at: Int): Int =
        ((this[at].toInt() and 0xFF) shl 24) or
            ((this[at + 1].toInt() and 0xFF) shl 16) or
            ((this[at + 2].toInt() and 0xFF) shl 8) or
            (this[at + 3].toInt() and 0xFF)
}
