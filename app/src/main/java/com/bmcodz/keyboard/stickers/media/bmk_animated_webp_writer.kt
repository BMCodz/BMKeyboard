/*
 * BM Keyboard - animated WebP writer
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.media

import java.io.ByteArrayOutputStream

/**
 * Puts still WebPs together into one animated WebP.
 *
 * Android can encode a still (`Bitmap.compress`) but not an animation, and an animated WebP is a
 * container around exactly the chunks a still is built from. So the platform encodes each frame as
 * a still, its picture chunks are lifted out, and this wraps them:
 *
 * ```
 * RIFF <size> WEBP
 *   VP8X  flags (animation, alpha), canvas size
 *   ANIM  background colour, loop count
 *   ANMF  frame 1: position, size, duration, flags, then its ALPH / VP8 / VP8L
 *   ANMF  frame 2 …
 * ```
 *
 * Each frame covers the whole canvas and replaces what was there (blending off), so no frame
 * depends on the one before it and the caller hands in finished pictures. Frames go in as already
 * compressed bytes and nothing else is kept, so a long animation never has to be held in memory all
 * at once.
 *
 * Nothing here touches android.graphics, so the container can be checked on the JVM.
 */
class AnimatedWebpWriter(private val width: Int, private val height: Int) {

    private val frames = ByteArrayOutputStream()

    var frameCount: Int = 0
        private set

    init {
        require(width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION) { "canvas $width x $height" }
    }

    /**
     * Adds a frame. [stillWebp] has to be a complete still WebP of the canvas's size; when it is
     * not, nothing is added and this returns false.
     */
    fun addFrame(stillWebp: ByteArray, durationMs: Int): Boolean {
        val picture = pictureChunks(stillWebp) ?: return false
        frames.fourCc("ANMF")
        frames.u32(ANMF_HEADER + picture.size)
        frames.u24(0) // x, stored halved
        frames.u24(0) // y, stored halved
        frames.u24(width - 1)
        frames.u24(height - 1)
        frames.u24(durationMs.coerceIn(0, MAX_U24))
        frames.write(NO_BLEND)
        frames.write(picture)
        // Every image chunk is already padded to an even length, so the frame body is even too and
        // needs no pad of its own.
        frameCount++
        return true
    }

    /** The finished file, once at least one frame has gone in. */
    fun build(): ByteArray {
        val body = ByteArrayOutputStream()
        body.fourCc("WEBP")

        body.fourCc("VP8X")
        body.u32(VP8X_PAYLOAD)
        body.write(FLAG_ANIMATION or FLAG_ALPHA)
        body.u24(0) // reserved
        body.u24(width - 1)
        body.u24(height - 1)

        body.fourCc("ANIM")
        body.u32(ANIM_PAYLOAD)
        body.u32(0) // background: transparent
        body.u16(0) // loop for ever

        frames.writeTo(body)

        val file = ByteArrayOutputStream(body.size() + RIFF_HEADER)
        file.fourCc("RIFF")
        file.u32(body.size())
        body.writeTo(file)
        return file.toByteArray()
    }

    /**
     * The chunks of [webp] that carry its picture (`ALPH`, `VP8 `, `VP8L`), each with its header
     * and padding, in the order they appear. Anything else a still may carry (`VP8X`, a colour
     * profile, EXIF, XMP) describes the file rather than a frame, and is left behind.
     */
    private fun pictureChunks(webp: ByteArray): ByteArray? {
        if (webp.size < 12) return null
        if (!webp.tag(0, "RIFF") || !webp.tag(8, "WEBP")) return null

        val kept = ByteArrayOutputStream()
        var sawPicture = false
        var at = 12
        while (at + 8 <= webp.size) {
            val size = webp.le32(at + 4)
            if (size < 0) return null
            val end = at + 8 + size
            if (end > webp.size) return null
            val picture = webp.tag(at, "VP8 ") || webp.tag(at, "VP8L")
            if (picture || webp.tag(at, "ALPH")) {
                kept.write(webp, at, 8 + size)
                if (size and 1 == 1) kept.write(0)
                sawPicture = sawPicture || picture
            }
            at += 8 + size + (size and 1)
        }
        if (!sawPicture) return null
        return kept.toByteArray()
    }

    private fun ByteArray.tag(at: Int, text: String): Boolean {
        if (at + 4 > size) return false
        for (i in text.indices) {
            if (this[at + i] != text[i].code.toByte()) return false
        }
        return true
    }

    private fun ByteArray.le32(at: Int): Int {
        var value = 0
        for (i in 0 until 4) value = value or ((this[at + i].toInt() and BYTE_MASK) shl (8 * i))
        return value
    }

    private fun ByteArrayOutputStream.fourCc(text: String) = text.forEach { write(it.code) }

    private fun ByteArrayOutputStream.u16(value: Int) {
        write(value and BYTE_MASK)
        write((value shr 8) and BYTE_MASK)
    }

    private fun ByteArrayOutputStream.u24(value: Int) {
        u16(value)
        write((value shr 16) and BYTE_MASK)
    }

    private fun ByteArrayOutputStream.u32(value: Int) {
        u24(value)
        write((value shr 24) and BYTE_MASK)
    }

    private companion object {
        const val RIFF_HEADER = 8
        const val VP8X_PAYLOAD = 10
        const val ANIM_PAYLOAD = 6
        const val ANMF_HEADER = 16
        const val FLAG_ANIMATION = 0x02
        const val FLAG_ALPHA = 0x10

        /** ANMF flags: bit 1 set means "do not blend", bit 0 clear means "do not dispose". */
        const val NO_BLEND = 0x02
        const val BYTE_MASK = 0xFF
        const val MAX_U24 = 0xFFFFFF
        const val MAX_DIMENSION = 16384
    }
}
