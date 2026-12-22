/*
 * BM Keyboard - GIF encoder
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.media

import java.io.OutputStream

/**
 * Writes an animated GIF with a transparent background, a frame at a time.
 *
 * Every frame arrives as a finished ARGB picture of the whole canvas. It gets a palette of its own
 * (up to 255 colours from a median cut, plus one index kept for "nothing here"), is cropped to the
 * part that has something in it, and asks the player to clear the canvas before the next frame, so
 * no frame leans on the one before it. Anything under half opacity comes out transparent.
 *
 * Pure Kotlin on purpose: this app has no native image engine, and GIF is only ever the fallback
 * for apps that will not take an animated WebP.
 */
class KotlinGifEncoder(private val out: OutputStream, private val width: Int, private val height: Int) {

    private var headerWritten = false
    private var done = false

    // Reused from frame to frame: a sticker is 30 to 60 frames, and each one would otherwise
    // allocate about a megabyte of tables.
    private val palette = Palette()
    private val lzw = Lzw(out)
    private var indices = ByteArray(0)

    init {
        require(width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION) { "canvas $width x $height" }
    }

    /** Adds one frame of `width * height` ARGB pixels, shown for [durationMs]. */
    fun addFrame(argb: IntArray, durationMs: Int) {
        require(argb.size == width * height) { "frame of ${argb.size} pixels on a $width x $height canvas" }
        check(!done) { "already finished" }
        if (!headerWritten) writeHeader()

        val box = drawnBounds(argb)
        palette.rebuild(argb)
        val bits = palette.bits

        // Graphic control: clear back to the background afterwards, and index 0 is the transparent
        // one.
        out.write(EXTENSION)
        out.write(GRAPHIC_CONTROL)
        out.write(GRAPHIC_CONTROL_SIZE)
        out.write((DISPOSE_BACKGROUND shl 2) or TRANSPARENT_FLAG)
        val ticks = (durationMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS) + HALF_TICK) / MS_PER_TICK
        u16(ticks)
        out.write(Palette.TRANSPARENT)
        out.write(0)

        out.write(IMAGE)
        u16(box.left)
        u16(box.top)
        u16(box.width)
        u16(box.height)
        out.write(LOCAL_TABLE_FLAG or (bits - 1))
        out.write(palette.rgb, 0, (1 shl bits) * RGB)

        val size = box.width * box.height
        if (indices.size < size) indices = ByteArray(size)
        var at = 0
        for (y in box.top until box.top + box.height) {
            val rowStart = y * width
            for (x in box.left until box.left + box.width) {
                indices[at] = palette.indexOf(argb[rowStart + x])
                at++
            }
        }
        lzw.encode(indices, size, maxOf(bits, MIN_CODE_BITS))
    }

    /** Writes the trailer. A file with no frames in it is still a valid, empty GIF. */
    fun finish() {
        if (done) return
        if (!headerWritten) writeHeader()
        out.write(TRAILER)
        out.flush()
        done = true
    }

    private fun writeHeader() {
        headerWritten = true
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        u16(width)
        u16(height)
        out.write(NO_GLOBAL_TABLE)
        out.write(0) // background index
        out.write(0) // aspect ratio
        // Loop for ever.
        out.write(EXTENSION)
        out.write(APPLICATION)
        out.write(APPLICATION_SIZE)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(LOOP_BLOCK_SIZE)
        out.write(1)
        u16(0)
        out.write(0)
    }

    private fun u16(value: Int) {
        out.write(value and BYTE_MASK)
        out.write((value shr 8) and BYTE_MASK)
    }

    private class Box(val left: Int, val top: Int, val width: Int, val height: Int)

    /** The smallest rectangle holding every pixel that will be drawn; one pixel when none will. */
    private fun drawnBounds(argb: IntArray): Box {
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) {
            val rowStart = y * width
            for (x in 0 until width) {
                if (argb[rowStart + x] ushr ALPHA_SHIFT < OPAQUE_FROM) continue
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        if (right < 0) return Box(0, 0, 1, 1)
        return Box(left, top, right - left + 1, bottom - top + 1)
    }

    /**
     * One frame's colours. Index 0 is the transparent one; the rest come from a median cut over the
     * frame's opaque pixels, counted at five bits a channel. There is one of these per encoder and
     * it is rebuilt in place for every frame.
     */
    private class Palette {

        val rgb = ByteArray((MAX_COLOURS + 1) * RGB)
        var bits = 1
            private set

        /** Bucket -> the palette index it ended up in. */
        private val lookup = ByteArray(BUCKETS)

        // Per bucket: how many pixels landed there, and the sum of each real channel, so a palette
        // entry is the mean of what it stands for rather than a bucket corner. Cleared every frame.
        private val pixels = IntArray(BUCKETS)
        private val channelSums = LongArray(BUCKETS * RGB)

        // The buckets in use, and the median cut's boxes: each box is a run of `used`, and one split
        // turns it into two.
        private val used = IntArray(BUCKETS)
        private val sortKeys = LongArray(BUCKETS)
        private val boxStart = IntArray(MAX_COLOURS)
        private val boxEnd = IntArray(MAX_COLOURS)
        private val boxWeight = LongArray(MAX_COLOURS)

        fun indexOf(argb: Int): Byte =
            if (argb ushr ALPHA_SHIFT < OPAQUE_FROM) TRANSPARENT.toByte() else lookup[bucketOf(argb)]

        fun rebuild(argb: IntArray) {
            for (pixel in argb) {
                if (pixel ushr ALPHA_SHIFT < OPAQUE_FROM) continue
                val at = bucketOf(pixel)
                pixels[at]++
                channelSums[at * RGB] += (pixel shr RED_SHIFT and BYTE_MASK).toLong()
                channelSums[at * RGB + 1] += (pixel shr GREEN_SHIFT and BYTE_MASK).toLong()
                channelSums[at * RGB + 2] += (pixel and BYTE_MASK).toLong()
            }

            var inUse = 0
            for (at in 0 until BUCKETS) {
                if (pixels[at] > 0) {
                    used[inUse] = at
                    inUse++
                }
            }

            val boxes = split(inUse)

            // Entry 0 is transparent, and the table is padded to a power of two: the only size a
            // GIF can declare.
            bits = 1
            while ((1 shl bits) < boxes + 1) bits++
            rgb.fill(0, 0, (1 shl bits) * RGB)

            for (index in 0 until boxes) {
                var weight = 0L
                var red = 0L
                var green = 0L
                var blue = 0L
                for (i in boxStart[index] until boxEnd[index]) {
                    val at = used[i]
                    weight += pixels[at]
                    red += channelSums[at * RGB]
                    green += channelSums[at * RGB + 1]
                    blue += channelSums[at * RGB + 2]
                    lookup[at] = (index + 1).toByte()
                }
                val entry = (index + 1) * RGB
                rgb[entry] = (red / weight).toByte()
                rgb[entry + 1] = (green / weight).toByte()
                rgb[entry + 2] = (blue / weight).toByte()
            }

            for (i in 0 until inUse) {
                val at = used[i]
                pixels[at] = 0
                channelSums[at * RGB] = 0
                channelSums[at * RGB + 1] = 0
                channelSums[at * RGB + 2] = 0
            }
        }

        private fun weightOf(from: Int, until: Int): Long {
            var total = 0L
            for (i in from until until) total += pixels[used[i]]
            return total
        }

        /**
         * Sorts `used[from, until)` by one channel, through a key that carries the channel above
         * the bucket: an `IntArray` range sorts by value, and there is no comparator to hand it.
         */
        private fun sortBy(from: Int, until: Int, channel: Int) {
            for (i in from until until) {
                val bucket = used[i]
                sortKeys[i] = (channelOf(bucket, channel).toLong() shl Int.SIZE_BITS) or bucket.toLong()
            }
            sortKeys.sort(from, until)
            for (i in from until until) used[i] = sortKeys[i].toInt()
        }

        /**
         * Median cut over the first [size] buckets of `used`: keep halving the heaviest box that
         * still holds more than one colour. Returns how many boxes there are.
         */
        private fun split(size: Int): Int {
            if (size == 0) return 0
            boxStart[0] = 0
            boxEnd[0] = size
            boxWeight[0] = weightOf(0, size)

            var boxes = 1
            while (boxes < MAX_COLOURS) {
                // The heaviest box that can still be split; on a tie, the first one.
                var target = -1
                for (i in 0 until boxes) {
                    val splittable = boxEnd[i] - boxStart[i] > 1
                    if (!splittable) continue
                    if (target < 0 || boxWeight[i] > boxWeight[target]) target = i
                }
                if (target < 0) break

                val from = boxStart[target]
                val until = boxEnd[target]

                // The channel the box is widest along; the first one on a tie.
                var widest = 0
                var widestSpan = -1
                for (channel in 0 until RGB) {
                    var low = Int.MAX_VALUE
                    var high = Int.MIN_VALUE
                    for (i in from until until) {
                        val value = channelOf(used[i], channel)
                        if (value < low) low = value
                        if (value > high) high = value
                    }
                    if (high - low > widestSpan) {
                        widestSpan = high - low
                        widest = channel
                    }
                }
                sortBy(from, until, widest)

                // Cut where half the pixels fall on either side, but never so that one side is
                // empty.
                var seen = 0L
                var cut = from + 1
                for (i in from until until - 1) {
                    seen += pixels[used[i]]
                    cut = i + 1
                    if (seen * 2 >= boxWeight[target]) break
                }

                boxEnd[target] = cut
                boxWeight[target] = weightOf(from, cut)
                boxStart[boxes] = cut
                boxEnd[boxes] = until
                boxWeight[boxes] = weightOf(cut, until)
                boxes++
            }
            return boxes
        }

        companion object {
            const val TRANSPARENT = 0
            private const val MAX_COLOURS = 255
            private const val BUCKET_BITS = 5
            private const val BUCKETS = 1 shl (BUCKET_BITS * RGB)
            private const val CHANNEL_MASK = (1 shl BUCKET_BITS) - 1
            private const val DROP_BITS = BYTE_BITS - BUCKET_BITS

            private fun bucketOf(argb: Int): Int {
                val r = (argb shr RED_SHIFT and BYTE_MASK) shr DROP_BITS
                val g = (argb shr GREEN_SHIFT and BYTE_MASK) shr DROP_BITS
                val b = (argb and BYTE_MASK) shr DROP_BITS
                return (r shl (BUCKET_BITS * 2)) or (g shl BUCKET_BITS) or b
            }

            private fun channelOf(bucket: Int, channel: Int): Int =
                (bucket shr (BUCKET_BITS * (2 - channel))) and CHANNEL_MASK
        }
    }

    /**
     * GIF's own LZW: variable-width codes, least significant bit first, packed into blocks of up to
     * 255 bytes.
     */
    private class Lzw(private val out: OutputStream) {

        // (prefix code, next byte) -> code, in an open-addressed table.
        private val keys = IntArray(TABLE_SIZE)
        private val values = IntArray(TABLE_SIZE)

        private val block = ByteArray(MAX_BLOCK)
        private var filled = 0
        private var bits = 0
        private var bitCount = 0

        /** Compresses the first [size] of [indices], with codes starting one bit wider than [dataBits]. */
        fun encode(indices: ByteArray, size: Int, dataBits: Int) {
            val clear = 1 shl dataBits
            val end = clear + 1
            bits = 0
            bitCount = 0
            out.write(dataBits)

            var codeWidth = dataBits + 1
            var next = end + 1
            keys.fill(EMPTY)
            emit(clear, codeWidth)

            var prefix = indices[0].toInt() and BYTE_MASK
            for (i in 1 until size) {
                val byte = indices[i].toInt() and BYTE_MASK
                val key = (prefix shl BYTE_BITS) or byte
                var slot = (key * HASH_MULTIPLIER ushr HASH_SHIFT) and TABLE_MASK
                while (keys[slot] != EMPTY && keys[slot] != key) slot = (slot + 1) and TABLE_MASK

                if (keys[slot] == key) {
                    prefix = values[slot]
                    continue
                }

                emit(prefix, codeWidth)
                prefix = byte
                if (next < MAX_CODES) {
                    keys[slot] = key
                    values[slot] = next
                    // The decoder widens one code later than the table grows.
                    if (next == (1 shl codeWidth)) codeWidth++
                    next++
                } else {
                    emit(clear, codeWidth)
                    keys.fill(EMPTY)
                    codeWidth = dataBits + 1
                    next = end + 1
                }
            }

            emit(prefix, codeWidth)
            emit(end, codeWidth)
            if (bitCount > 0) put(bits and BYTE_MASK)
            flush()
            out.write(0)
        }

        private fun emit(code: Int, width: Int) {
            bits = bits or (code shl bitCount)
            bitCount += width
            while (bitCount >= BYTE_BITS) {
                put(bits and BYTE_MASK)
                bits = bits ushr BYTE_BITS
                bitCount -= BYTE_BITS
            }
        }

        private fun put(byte: Int) {
            block[filled] = byte.toByte()
            filled++
            if (filled == MAX_BLOCK) flush()
        }

        private fun flush() {
            if (filled == 0) return
            out.write(filled)
            out.write(block, 0, filled)
            filled = 0
        }

        private companion object {
            const val MAX_CODES = 4096
            const val TABLE_SIZE = 16384
            const val TABLE_MASK = TABLE_SIZE - 1
            const val EMPTY = -1
            const val MAX_BLOCK = 255
            const val HASH_MULTIPLIER = -1640531535 // 2^32 / the golden ratio
            const val HASH_SHIFT = 18
        }
    }

    private companion object {
        const val EXTENSION = 0x21
        const val GRAPHIC_CONTROL = 0xF9
        const val GRAPHIC_CONTROL_SIZE = 4
        const val APPLICATION = 0xFF
        const val APPLICATION_SIZE = 11
        const val LOOP_BLOCK_SIZE = 3
        const val IMAGE = 0x2C
        const val TRAILER = 0x3B
        const val NO_GLOBAL_TABLE = 0x70
        const val LOCAL_TABLE_FLAG = 0x80
        const val DISPOSE_BACKGROUND = 2
        const val TRANSPARENT_FLAG = 1
        const val MIN_CODE_BITS = 2
        const val RGB = 3
        const val BYTE_MASK = 0xFF
        const val BYTE_BITS = 8
        const val ALPHA_SHIFT = 24
        const val RED_SHIFT = 16
        const val GREEN_SHIFT = 8

        /** Half opacity and above is drawn; below it is not. */
        const val OPAQUE_FROM = 128
        const val MS_PER_TICK = 10
        const val HALF_TICK = 5

        /** A player reads a delay under two ticks as unset and stretches it to a tenth of a second. */
        const val MIN_DELAY_MS = 20
        const val MAX_DELAY_MS = 655_350
        const val MAX_DIMENSION = 65_535
    }
}
