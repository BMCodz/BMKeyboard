/*
 * BM Keyboard - animated WebP to animated GIF
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.media

import java.io.ByteArrayOutputStream

/**
 * Splits an animated WebP into its frames, each as a still WebP.
 *
 * Android will play an animated WebP but gives no way to ask it for the frames, so the platform
 * cannot be the source. Each frame inside the container is made of the same chunks a still WebP
 * is, though: lift one out, put a still header in front of it, and the platform decodes it. What
 * comes back is the frames as stills, each with its place on the canvas, how long it shows and how
 * it meets the frame before it. Putting them together is the transcoder's job, because that needs
 * a bitmap and this needs nothing but bytes.
 */
object AnimatedWebpReader {

    /** One frame: a complete still WebP of [width] × [height], drawn at [x], [y]. */
    class Frame(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val durationMs: Int,
        /** Draw over what is already there using alpha; false replaces it. */
        val blend: Boolean,
        /** Clear this frame's rectangle before the next frame is drawn. */
        val disposeToBackground: Boolean,
        val still: ByteArray,
    )

    class Animation(val width: Int, val height: Int, val frames: List<Frame>)

    /** True when the header of [bytes] says this is an animated WebP. */
    fun isAnimated(bytes: ByteArray): Boolean {
        if (bytes.size <= FLAGS_AT) return false
        if (!bytes.tag(0, "RIFF") || !bytes.tag(8, "WEBP")) return false
        if (!bytes.tag(FIRST_CHUNK, "VP8X")) return false
        return bytes[FLAGS_AT].toInt() and ANIMATION_FLAG != 0
    }

    /** The frames in [bytes], or null when this is not an animated WebP or is cut short. */
    fun read(bytes: ByteArray): Animation? {
        if (!isAnimated(bytes) || bytes.size < FLAGS_AT + VP8X_BODY) return null
        val width = bytes.le24(FLAGS_AT + 4) + 1
        val height = bytes.le24(FLAGS_AT + 7) + 1

        val frames = ArrayList<Frame>()
        var at = FIRST_CHUNK
        while (at + CHUNK <= bytes.size) {
            val size = bytes.le32(at + 4)
            if (size < 0) return null
            val end = at + CHUNK + size
            if (end > bytes.size) return null
            if (bytes.tag(at, "ANMF")) {
                frames.add(frameAt(bytes, at + CHUNK, end) ?: return null)
            }
            // Chunks sit on even offsets, so an odd body is followed by a pad byte.
            at = end + (size and 1)
        }
        if (frames.isEmpty()) return null
        return Animation(width, height, frames)
    }

    private fun frameAt(bytes: ByteArray, start: Int, end: Int): Frame? {
        if (end - start < ANMF_HEADER) return null
        val width = bytes.le24(start + 6) + 1
        val height = bytes.le24(start + 9) + 1
        val flags = bytes[start + 15].toInt()
        val body = start + ANMF_HEADER

        // A lossy frame with transparency only says so in an extended header; a lossless one keeps
        // its alpha inside the bitstream.
        val alpha = bytes.holds(body, end, "ALPH") ?: return null
        val payload = ByteArrayOutputStream(end - body + VP8X_BODY + CHUNK + 4)
        payload.tag("WEBP")
        if (alpha) {
            payload.tag("VP8X")
            payload.le32(VP8X_BODY)
            payload.write(ALPHA_FLAG)
            payload.le24(0)
            payload.le24(width - 1)
            payload.le24(height - 1)
        }
        payload.write(bytes, body, end - body)
        if ((end - body) and 1 == 1) payload.write(0)

        val still = ByteArrayOutputStream(payload.size() + 8)
        still.tag("RIFF")
        still.le32(payload.size())
        payload.writeTo(still)

        return Frame(
            // Offsets are stored divided by two.
            x = bytes.le24(start) * 2,
            y = bytes.le24(start + 3) * 2,
            width = width,
            height = height,
            durationMs = bytes.le24(start + 12),
            blend = flags and NO_BLEND_FLAG == 0,
            disposeToBackground = flags and DISPOSE_FLAG != 0,
            still = still.toByteArray(),
        )
    }

    /** Whether the chunks in `[start, end)` contain [tag]; null when they do not add up. */
    private fun ByteArray.holds(start: Int, end: Int, wanted: String): Boolean? {
        var at = start
        var seen = false
        while (at + CHUNK <= end) {
            val size = le32(at + 4)
            if (size < 0 || at + CHUNK + size > end) return null
            if (tag(at, wanted)) seen = true
            at += CHUNK + size + (size and 1)
        }
        return seen
    }

    private fun ByteArray.tag(at: Int, text: String): Boolean {
        if (at + 4 > size) return false
        for (i in text.indices) {
            if (this[at + i] != text[i].code.toByte()) return false
        }
        return true
    }

    private fun ByteArray.le24(at: Int): Int {
        val b0 = this[at].toInt() and BYTE_MASK
        val b1 = (this[at + 1].toInt() and BYTE_MASK) shl 8
        val b2 = (this[at + 2].toInt() and BYTE_MASK) shl 16
        return b0 or b1 or b2
    }

    private fun ByteArray.le32(at: Int): Int = le24(at) or ((this[at + 3].toInt() and BYTE_MASK) shl 24)

    private fun ByteArrayOutputStream.tag(text: String) = text.forEach { write(it.code) }

    private fun ByteArrayOutputStream.le24(value: Int) {
        write(value and BYTE_MASK)
        write((value shr 8) and BYTE_MASK)
        write((value shr 16) and BYTE_MASK)
    }

    private fun ByteArrayOutputStream.le32(value: Int) {
        le24(value)
        write((value shr 24) and BYTE_MASK)
    }

    private const val CHUNK = 8
    private const val VP8X_BODY = 10
    private const val ANMF_HEADER = 16

    /** Where the VP8X flag byte sits in a file that opens with a VP8X chunk. */
    private const val FLAGS_AT = 20
    private const val FIRST_CHUNK = 12
    private const val ANIMATION_FLAG = 0x02
    private const val ALPHA_FLAG = 0x10
    private const val NO_BLEND_FLAG = 0x02
    private const val DISPOSE_FLAG = 0x01
    private const val BYTE_MASK = 0xFF
}
