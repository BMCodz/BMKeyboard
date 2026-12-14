package org.iosclone.keyboard.stickers.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimatedWebpWriterTest {

    private fun u32(value: Int): ByteArray = byteArrayOf(
        value.toByte(),
        (value ushr 8).toByte(),
        (value ushr 16).toByte(),
        (value ushr 24).toByte(),
    )

    private fun stillWebp(payload: ByteArray): ByteArray {
        val chunk = "VP8 ".toByteArray(Charsets.US_ASCII) + u32(payload.size) + payload +
            if (payload.size and 1 == 1) byteArrayOf(0) else ByteArray(0)
        val body = "WEBP".toByteArray(Charsets.US_ASCII) + chunk
        return "RIFF".toByteArray(Charsets.US_ASCII) + u32(body.size) + body
    }

    @Test fun buildsAnimatedContainerThatReadsBack() {
        val writer = AnimatedWebpWriter(2, 2)
        assertTrue(writer.addFrame(stillWebp(byteArrayOf(1, 2, 3, 4)), 100))
        assertTrue(writer.addFrame(stillWebp(byteArrayOf(5, 6, 7, 8)), 250))
        assertEquals(2, writer.frameCount)

        val bytes = writer.build()
        assertTrue(AnimatedWebpReader.isAnimated(bytes))
        val animation = AnimatedWebpReader.read(bytes)
        assertNotNull(animation)
        assertEquals(2, animation!!.width)
        assertEquals(2, animation.height)
        assertEquals(2, animation.frames.size)
        assertEquals(100, animation.frames[0].durationMs)
        assertEquals(250, animation.frames[1].durationMs)
        assertEquals(2, animation.frames[0].width)
        assertEquals(2, animation.frames[0].height)
    }

    @Test fun rejectsSomethingThatIsNotAStillWebp() {
        val writer = AnimatedWebpWriter(2, 2)
        assertFalse(writer.addFrame(byteArrayOf(1, 2, 3), 100))
        assertEquals(0, writer.frameCount)
    }

    @Test fun readerRejectsRandomBytes() {
        assertFalse(AnimatedWebpReader.isAnimated(byteArrayOf(1, 2, 3, 4)))
        assertEquals(null, AnimatedWebpReader.read(byteArrayOf(1, 2, 3, 4)))
    }
}
