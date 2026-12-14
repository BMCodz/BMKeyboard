package org.iosclone.keyboard.stickers.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AnimatedWebpToGifTest {

    private fun stillWebp(color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        bitmap.setPixel(4, 4, color)
        val out = ByteArrayOutputStream()
        @Suppress("DEPRECATION")
        assertTrue(bitmap.compress(Bitmap.CompressFormat.WEBP, 80, out))
        bitmap.recycle()
        return out.toByteArray()
    }

    @Test fun transcodesAnimatedWebpToGif() {
        val writer = AnimatedWebpWriter(8, 8)
        assertTrue(writer.addFrame(stillWebp(Color.RED), 100))
        assertTrue(writer.addFrame(stillWebp(Color.GREEN), 100))

        val dir = Files.createTempDirectory("bmk-webp-gif").toFile()
        try {
            val webp = File(dir, "in.webp").apply { writeBytes(writer.build()) }
            val gif = File(dir, "out.gif")
            assertTrue(AnimatedWebpToGif.transcode(webp, gif))
            assertTrue(gif.length() > 0)
            val bytes = gif.readBytes()
            assertEquals("GIF89a", String(bytes, 0, 6, Charsets.US_ASCII))
            val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            assertNotNull(image)
            assertEquals(8, image!!.width)
            assertEquals(8, image.height)
            image.recycle()
        } finally {
            dir.deleteRecursively()
        }
    }
}
