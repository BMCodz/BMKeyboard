package org.iosclone.keyboard.stickers.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppFolderImportTest {

    @Test fun trayIconIsLeftOutByName() {
        val names = listOf("tray.png", "sticker_a.webp", "sticker_b.webp")
        assertEquals(
            listOf("sticker_a.webp", "sticker_b.webp"),
            WhatsAppFolderImport.stickerEntries(names),
        )
    }

    @Test fun lonePngBesideOnlyWebpsIsTheTray() {
        val names = listOf("cover.png", "a.webp", "b.webp")
        assertEquals(listOf("a.webp", "b.webp"), WhatsAppFolderImport.stickerEntries(names))
    }

    @Test fun aSinglePngIsKeptWhenThereIsNoOtherSticker() {
        val names = listOf("only.png")
        assertEquals(names, WhatsAppFolderImport.stickerEntries(names))
    }

    @Test fun anAllPngFolderKeepsEveryPicture() {
        val names = listOf("one.png", "two.png", "three.png")
        assertEquals(names, WhatsAppFolderImport.stickerEntries(names))
    }

    @Test fun nonImagesAreIgnored() {
        val names = listOf("notes.txt", "a.webp", "b.jpg", "c.jpeg", "d.gif", "e.bin")
        assertEquals(listOf("a.webp", "b.jpg", "c.jpeg", "d.gif"), WhatsAppFolderImport.stickerEntries(names))
    }

    @Test fun extensionMatchingIsCaseInsensitiveAndPathAware() {
        val names = listOf("Sub/TRAY.PNG", "Sub/Sticker.WEBP")
        assertEquals(listOf("Sub/Sticker.WEBP"), WhatsAppFolderImport.stickerEntries(names))
        assertTrue(WhatsAppFolderImport.stickerEntries(emptyList()).isEmpty())
    }
}
