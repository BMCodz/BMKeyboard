package org.iosclone.keyboard.stickers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The link resolver is a trust boundary: the text comes out of a text field
 * and every address it produces gets fetched. Plain http is refused rather
 * than upgraded, and a lookalike host is not the service it spells.
 */
class StickerLinkTest {

    private val packId = "fb535407d2f6497ec074df8b9c51dd1d"
    private val packKey = "17e971c134035622781d2ee249e6473b774583750b68c11bb82b7509c68b6dfd"

    @Test
    fun `a signal art link is a pack and not a web page`() {
        assertEquals(
            StickerLinkTarget.Signal(packId, packKey),
            StickerLink.resolve("https://signal.art/addstickers/#pack_id=$packId&pack_key=$packKey"),
        )
    }

    @Test
    fun `the form Signal itself opens is the same pack`() {
        assertEquals(
            StickerLinkTarget.Signal(packId, packKey),
            StickerLink.resolve("sgnl://addstickers?pack_id=$packId&pack_key=$packKey"),
        )
    }

    @Test
    fun `a pack link is found inside a shared message, in either order and any case`() {
        assertEquals(
            StickerLinkTarget.Signal(packId, packKey),
            StickerLink.resolve("Try these! https://signal.art/addstickers/#pack_key=${packKey.uppercase()}&pack_id=$packId."),
        )
    }

    @Test
    fun `a pack link with a half of the wrong length or characters is not a pack`() {
        assertTrue(
            StickerLink.resolve("https://signal.art/addstickers/#pack_id=abc123&pack_key=$packKey")
                !is StickerLinkTarget.Signal,
        )
        assertTrue(
            StickerLink.resolve("https://signal.art/addstickers/#pack_id=$packId")
                !is StickerLinkTarget.Signal,
        )
        assertTrue(
            StickerLink.resolve(
                "https://signal.art/addstickers/#pack_id=${packId.replaceRange(0, 1, "z")}&pack_key=$packKey",
            ) !is StickerLinkTarget.Signal,
        )
    }

    @Test
    fun `plain http is refused rather than upgraded`() {
        assertEquals(
            StickerLinkTarget.Insecure,
            StickerLink.resolve("http://signal.art/addstickers/#pack_id=$packId&pack_key=$packKey"),
        )
        assertEquals(
            StickerLinkTarget.Insecure,
            StickerLink.resolve("http://t.me/addstickers/Animals"),
        )
    }

    @Test
    fun `a lookalike host is not Signal`() {
        assertTrue(
            StickerLink.resolve("https://signal.art.example.com/addstickers/#pack_id=$packId&pack_key=$packKey")
                !is StickerLinkTarget.Signal,
        )
    }

    @Test
    fun `a telegram set link resolves to the set in every form it is shared in`() {
        val set = StickerLinkTarget.Telegram("Animals_by_StickerBot")
        assertEquals(set, StickerLink.resolve("https://t.me/addstickers/Animals_by_StickerBot"))
        assertEquals(set, StickerLink.resolve("https://telegram.me/addstickers/Animals_by_StickerBot/"))
        assertEquals(set, StickerLink.resolve("https://www.t.me/addstickers/Animals_by_StickerBot?startapp=1"))
        assertEquals(set, StickerLink.resolve("Look at these https://t.me/addstickers/Animals_by_StickerBot."))
        assertEquals(set, StickerLink.resolve("tg://addstickers?set=Animals_by_StickerBot"))
        assertEquals(set, StickerLink.resolve("tg://addstickers?foo=1&set=Animals_by_StickerBot"))
        assertEquals(
            StickerLinkTarget.Telegram("CoolEmoji"),
            StickerLink.resolve("https://t.me/addemoji/CoolEmoji"),
        )
    }

    @Test
    fun `other telegram links and lookalike hosts are not sets`() {
        for (link in listOf(
            "https://t.me/durov",
            "https://t.me/addstickers/",
            "https://t.me.example.com/addstickers/Animals",
            "https://t.me/addstickers/${"a".repeat(65)}",
            "tg://resolve?domain=durov",
        )) {
            val resolved = StickerLink.resolve(link)
            assertTrue("$link resolved to $resolved", resolved !is StickerLinkTarget.Telegram)
        }
    }

    @Test
    fun `the address is taken out of the sentence around it`() {
        assertEquals(
            "https://example.com/a.flex",
            StickerLink.urlIn("Try https://example.com/a.flex."),
        )
        assertTrue(StickerLink.resolve("just a message") is StickerLinkTarget.None)
        assertTrue(StickerLink.resolve("") is StickerLinkTarget.None)
    }
}
