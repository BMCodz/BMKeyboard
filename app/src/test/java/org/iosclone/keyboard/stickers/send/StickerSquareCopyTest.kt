package org.iosclone.keyboard.stickers.send

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import org.iosclone.keyboard.stickers.StickerFormatDetector
import org.iosclone.keyboard.stickers.StickerLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StickerSquareCopyTest {

    private fun png(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        bitmap.setPixel(width / 2, height / 2, Color.RED)
        val out = ByteArrayOutputStream()
        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        bitmap.recycle()
        return out.toByteArray()
    }

    @Test fun letterboxesAStillOnATransparentSquare() {
        val source = png(100, 50)
        val square = StickerSquareCopy.make(source)
        assertNotNull(square)
        assertTrue(StickerFormatDetector.isWebp(square!!))
        val bitmap = BitmapFactory.decodeByteArray(square, 0, square.size)
        assertEquals(StickerLimits.TARGET_SIZE, bitmap.width)
        assertEquals(StickerLimits.TARGET_SIZE, bitmap.height)
        // The picture is centred, so the canvas corners stay transparent.
        assertEquals(0, Color.alpha(bitmap.getPixel(0, 0)))
        assertEquals(0, Color.alpha(bitmap.getPixel(bitmap.width - 1, bitmap.height - 1)))
        assertTrue(Color.alpha(bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)) > 0)
        bitmap.recycle()
    }

    @Test fun anAlreadySquareStickerNeedsNothingDoing() {
        val bitmap = Bitmap.createBitmap(StickerLimits.TARGET_SIZE, StickerLimits.TARGET_SIZE, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        bitmap.setPixel(10, 10, Color.BLUE)
        val out = ByteArrayOutputStream()
        assertTrue(bitmap.compress(Bitmap.CompressFormat.WEBP, 80, out))
        bitmap.recycle()
        assertNull(StickerSquareCopy.make(out.toByteArray()))
    }

    @Test fun animatedWebpIsNeverFlattened() {
        val header = ByteArray(24)
        "RIFF".toByteArray().copyInto(header, 0)
        "WEBP".toByteArray().copyInto(header, 8)
        "VP8X".toByteArray().copyInto(header, 12)
        header[20] = 0x02
        assertNull(StickerSquareCopy.make(header))
    }

    @Test fun garbageIsRefused() {
        assertNull(StickerSquareCopy.make(ByteArray(0)))
        assertNull(StickerSquareCopy.make(byteArrayOf(1, 2, 3, 4)))
    }
}
