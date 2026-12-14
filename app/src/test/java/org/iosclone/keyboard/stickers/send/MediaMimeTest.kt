package org.iosclone.keyboard.stickers.send

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaMimeTest {

    @Test fun webpOffersWhatsAppTypeFirst() {
        assertEquals(
            listOf(MediaMime.WHATSAPP_STICKER, MediaMime.WEBP),
            MediaMime.candidates(MediaMime.WEBP),
        )
    }

    @Test fun otherTypesAreOfferedAlone() {
        assertEquals(listOf(MediaMime.GIF), MediaMime.candidates(MediaMime.GIF))
        assertEquals(listOf(MediaMime.PNG), MediaMime.candidates(MediaMime.PNG))
    }

    @Test fun whatsAppTypeMeansASquareSticker() {
        assertTrue(MediaMime.needsSquareSticker(MediaMime.WHATSAPP_STICKER, "com.whatsapp"))
    }

    @Test fun messengerNeedsASquareEvenForPlainWebp() {
        assertTrue(MediaMime.needsSquareSticker(MediaMime.WEBP, "com.facebook.orca"))
        assertTrue(MediaMime.needsSquareSticker(MediaMime.WEBP, "com.facebook.mlite"))
        assertFalse(MediaMime.needsSquareSticker(MediaMime.WEBP, "com.example.chat"))
    }

    @Test fun otherTypesNeverNeedSquaring() {
        assertFalse(MediaMime.needsSquareSticker(MediaMime.GIF, "com.whatsapp"))
        assertFalse(MediaMime.needsSquareSticker(MediaMime.PNG, "com.facebook.orca"))
        assertFalse(MediaMime.needsSquareSticker(null, "com.whatsapp"))
    }

    @Test fun animationGoesAsGifOnlyWhenWhatsAppTypeIsNotTaken() {
        assertTrue(MediaMime.animatedGoesAsGif(MediaMime.WEBP, fieldTakesGif = true))
        assertTrue(MediaMime.animatedGoesAsGif(null, fieldTakesGif = true))
        assertFalse(MediaMime.animatedGoesAsGif(MediaMime.WHATSAPP_STICKER, fieldTakesGif = true))
        assertFalse(MediaMime.animatedGoesAsGif(MediaMime.WEBP, fieldTakesGif = false))
    }

    @Test fun extensionsMatchTheType() {
        assertEquals("webp", MediaMime.extension(MediaMime.WEBP))
        assertEquals("webp", MediaMime.extension(MediaMime.WHATSAPP_STICKER))
        assertEquals("gif", MediaMime.extension(MediaMime.GIF))
        assertEquals("png", MediaMime.extension(MediaMime.PNG))
        assertEquals("jpg", MediaMime.extension(MediaMime.JPEG))
        assertEquals("jpg", MediaMime.extension("image/unknown"))
    }
}
