package org.iosclone.keyboard.stickers

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StickerMediaProcessorTest {

    private fun png(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        bitmap.setPixel(width / 2, height / 2, Color.RED)
        val out = ByteArrayOutputStream()
        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        bitmap.recycle()
        return out.toByteArray()
    }

    private fun gzip(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    private fun u32(value: Int): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte(),
    )

    private fun chunk(type: String, payload: ByteArray): ByteArray =
        u32(payload.size) + type.toByteArray(Charsets.US_ASCII) + payload + u32(0)

    private fun apng(): ByteArray {
        val signature = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        return signature +
            chunk("IHDR", ByteArray(13)) +
            chunk("acTL", u32(3) + u32(0)) +
            chunk("IDAT", byteArrayOf(1, 2, 3))
    }

    @Test fun convertsStillPngToWebp() {
        val result = StickerMediaProcessor.process(png(8, 8))
        assertTrue(result is StickerMediaProcessor.Result.Ok)
        val sticker = (result as StickerMediaProcessor.Result.Ok).sticker
        assertEquals(StickerFormat.WEBP, sticker.format)
        assertEquals("image/webp", sticker.mime)
        assertEquals(false, sticker.animated)
        assertTrue(sticker.bytes.isNotEmpty())
        val decoded = BitmapFactory.decodeByteArray(sticker.bytes, 0, sticker.bytes.size)
        assertEquals(8, decoded.width)
        assertEquals(8, decoded.height)
        decoded.recycle()
    }

    @Test fun scalesDownHugeStillsWithoutUpscalingSmallOnes() {
        val huge = StickerMediaProcessor.process(png(2000, 1000))
        assertTrue(huge is StickerMediaProcessor.Result.Ok)
        val hugeSticker = (huge as StickerMediaProcessor.Result.Ok).sticker
        val decoded = BitmapFactory.decodeByteArray(hugeSticker.bytes, 0, hugeSticker.bytes.size)
        assertEquals(StickerLimits.MAX_STILL_SIDE, maxOf(decoded.width, decoded.height))
        decoded.recycle()

        val small = StickerMediaProcessor.process(png(16, 8))
        assertTrue(small is StickerMediaProcessor.Result.Ok)
        val smallSticker = (small as StickerMediaProcessor.Result.Ok).sticker
        val smallDecoded = BitmapFactory.decodeByteArray(smallSticker.bytes, 0, smallSticker.bytes.size)
        assertEquals(16, smallDecoded.width)
        assertEquals(8, smallDecoded.height)
        assertEquals(2f, smallSticker.aspectRatio)
        smallDecoded.recycle()
    }

    @Test fun preservesAnimatedAndVideoFormatsByteForByte() {
        val gif = "GIF89a".toByteArray(Charsets.US_ASCII) + ByteArray(8)
        val webm = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 1, 2, 3)
        val tgs = gzip("""{"v":"5.7.4","layers":[]}""")
        val apng = apng()

        val cases = listOf(
            gif to StickerFormat.GIF,
            webm to StickerFormat.WEBM,
            tgs to StickerFormat.TGS,
            apng to StickerFormat.APNG,
        )
        for ((bytes, format) in cases) {
            val result = StickerMediaProcessor.process(bytes)
            assertTrue("$format should be accepted", result is StickerMediaProcessor.Result.Ok)
            val sticker = (result as StickerMediaProcessor.Result.Ok).sticker
            assertEquals(format, sticker.format)
            assertEquals(format.mime, sticker.mime)
            assertEquals(true, sticker.animated)
            assertEquals(false, sticker.flattened)
            assertEquals(bytes.toList(), sticker.bytes.toList())
        }
    }

    @Test fun rejectsUnknownBytesAndOversizedSources() {
        assertEquals(StickerMediaProcessor.Result.NotAnImage, StickerMediaProcessor.process(byteArrayOf(1, 2, 3)))
        val oversized = ByteArray((StickerLimits.MAX_SOURCE_BYTES + 1).toInt())
        assertEquals(StickerMediaProcessor.Result.TooLarge, StickerMediaProcessor.process(oversized))
    }
}
