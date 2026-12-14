package org.iosclone.keyboard.stickers.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class KotlinGifEncoderTest {

    private fun u16At(bytes: ByteArray, at: Int): Int =
        (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)

    @Test fun writesAReadableAnimatedGif() {
        val width = 4
        val height = 4
        val first = IntArray(width * height)
        val second = IntArray(width * height)
        first[1 * width + 1] = 0xFFFF0000.toInt()
        second[2 * width + 2] = 0xFF00FF00.toInt()

        val out = ByteArrayOutputStream()
        val encoder = KotlinGifEncoder(out, width, height)
        encoder.addFrame(first, 100)
        encoder.addFrame(second, 200)
        encoder.finish()

        val bytes = out.toByteArray()
        assertEquals("GIF89a", String(bytes, 0, 6, Charsets.US_ASCII))
        assertEquals(0x3B, bytes.last().toInt() and 0xFF)
        // Logical screen descriptor, little-endian.
        assertEquals(width, u16At(bytes, 6))
        assertEquals(height, u16At(bytes, 8))
        // The image descriptor follows the global header and loop extension.
        assertTrue(bytes.any { (it.toInt() and 0xFF) == 0x2C })
    }

    @Test fun anEmptyGifIsStillValid() {
        val out = ByteArrayOutputStream()
        KotlinGifEncoder(out, 2, 2).finish()
        val bytes = out.toByteArray()
        assertTrue(bytes.size > 6)
        assertEquals(0x3B, bytes.last().toInt() and 0xFF)
    }
}
