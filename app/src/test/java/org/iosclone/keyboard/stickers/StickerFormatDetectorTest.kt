package org.iosclone.keyboard.stickers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class StickerFormatDetectorTest {

    private val pngSignature = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    )

    private fun png(vararg chunks: ByteArray): ByteArray =
        pngSignature + chunks.fold(ByteArray(0)) { acc, chunk -> acc + chunk }

    private fun chunk(type: String, payload: ByteArray): ByteArray =
        u32(payload.size) + type.toByteArray(Charsets.US_ASCII) + payload + u32(0)

    private fun u32(value: Int): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte(),
    )

    private fun stillPng(): ByteArray = png(
        chunk("IHDR", ByteArray(13)),
        chunk("IDAT", byteArrayOf(1, 2, 3)),
    )

    private fun apng(frames: Int): ByteArray = png(
        chunk("IHDR", ByteArray(13)),
        chunk("acTL", u32(frames) + u32(0)),
        chunk("IDAT", byteArrayOf(1, 2, 3)),
    )

    private fun stillWebp(): ByteArray {
        val image = "VP8 ".toByteArray(Charsets.US_ASCII) + u32(4) + byteArrayOf(1, 2, 3, 4)
        val body = "WEBP".toByteArray(Charsets.US_ASCII) + image
        return "RIFF".toByteArray(Charsets.US_ASCII) + u32(body.size) + body
    }

    private fun animatedWebp(): ByteArray {
        val header = "RIFF".toByteArray(Charsets.US_ASCII) + u32(4 + 8 + 10) +
            "WEBP".toByteArray(Charsets.US_ASCII) +
            "VP8X".toByteArray(Charsets.US_ASCII) + u32(10) +
            byteArrayOf(0x02, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        return header
    }

    private fun gzip(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    @Test fun detectsStills() {
        assertEquals(StickerFormat.PNG, StickerFormatDetector.detect(stillPng()))
        assertEquals(StickerFormat.JPEG, StickerFormatDetector.detect(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertEquals(StickerFormat.GIF, StickerFormatDetector.detect("GIF89a".toByteArray(Charsets.US_ASCII)))
        assertEquals(StickerFormat.WEBP, StickerFormatDetector.detect(stillWebp()))
    }

    @Test fun detectsAnimations() {
        assertEquals(StickerFormat.ANIMATED_WEBP, StickerFormatDetector.detect(animatedWebp()))
        assertTrue(StickerFormatDetector.isAnimatedWebp(animatedWebp()))
        assertFalse(StickerFormatDetector.isAnimatedWebp(stillWebp()))
    }

    @Test fun detectsApngAndOneFrameApngIsPng() {
        assertEquals(StickerFormat.APNG, StickerFormatDetector.detect(apng(3)))
        assertEquals(StickerFormat.PNG, StickerFormatDetector.detect(apng(1)))
    }

    @Test fun detectsTgsAndRejectsOrdinaryGzip() {
        val lottie = """{"v":"5.7.4","fr":30,"layers":[]}"""
        assertEquals(StickerFormat.TGS, StickerFormatDetector.detect(gzip(lottie)))
        assertEquals(StickerFormat.UNKNOWN, StickerFormatDetector.detect(gzip("hello world")))
    }

    @Test fun detectsWebm() {
        assertEquals(
            StickerFormat.WEBM,
            StickerFormatDetector.detect(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0, 0)),
        )
    }

    @Test fun unknownBytesAreUnknown() {
        assertEquals(StickerFormat.UNKNOWN, StickerFormatDetector.detect(byteArrayOf(1, 2, 3, 4)))
        assertEquals(StickerFormat.UNKNOWN, StickerFormatDetector.detect(ByteArray(0)))
    }
}
