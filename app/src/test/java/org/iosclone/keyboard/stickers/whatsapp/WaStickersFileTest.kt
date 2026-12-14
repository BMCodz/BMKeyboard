package org.iosclone.keyboard.stickers.whatsapp

import org.iosclone.keyboard.stickers.ProcessedSticker
import org.iosclone.keyboard.stickers.StickerFormat
import org.iosclone.keyboard.stickers.StickerImportResult
import org.iosclone.keyboard.stickers.StickerPackStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class WaStickersFileTest {

    private lateinit var dir: File
    private lateinit var store: StickerPackStore

    private val normalize: (ByteArray) -> ProcessedSticker = { bytes ->
        ProcessedSticker(bytes, "image/webp", StickerFormat.WEBP, false, 1f)
    }

    @Before fun setUp() {
        dir = Files.createTempDirectory("bmk-wastickers-test").toFile()
        store = StickerPackStore(dir)
    }

    @After fun tearDown() {
        dir.deleteRecursively()
    }

    private fun zip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun pack(title: String = "Cats", author: String = "BMCodz"): ByteArray = zip(
        mapOf(
            "title.txt" to title.toByteArray(),
            "author.txt" to author.toByteArray(),
            "tray.png" to byteArrayOf(9, 9, 9),
            "sticker_1.webp" to byteArrayOf(1, 2, 3),
            "sticker_2.webp" to byteArrayOf(4, 5, 6),
        )
    )

    @Test fun importsTitleAndStickersByteForByte() {
        val result = WaStickersFile.import(
            ByteArrayInputStream(pack()),
            store,
            defaultName = "Imported",
            now = 1000L,
            normalize = normalize,
        )
        assertTrue(result is StickerImportResult.Imported)
        val imported = result as StickerImportResult.Imported
        assertEquals("Cats", imported.pack.name)
        assertEquals("whatsapp", imported.pack.source)
        assertEquals(2, imported.pack.stickers.size)
        val first = imported.pack.stickers.first()
        assertTrue(store.fileFor(imported.pack.id, first)!!.readBytes().contentEquals(byteArrayOf(1, 2, 3)))
        assertTrue(imported.repairs.isEmpty())
    }

    @Test fun fallsBackToTheDefaultNameWhenThereIsNoTitle() {
        val bytes = zip(
            mapOf(
                "author.txt" to "someone".toByteArray(),
                "a.webp" to byteArrayOf(1),
            )
        )
        val result = WaStickersFile.import(ByteArrayInputStream(bytes), store, defaultName = "Picked file", normalize = normalize)
        assertEquals("Picked file", (result as StickerImportResult.Imported).pack.name)
    }

    @Test fun storeSourceOverridesWhatsAppProvenance() {
        val result = WaStickersFile.import(
            ByteArrayInputStream(pack()),
            store,
            defaultName = "Imported",
            source = "store:cats",
            normalize = normalize,
        )
        assertEquals("store:cats", (result as StickerImportResult.Imported).pack.source)
    }

    @Test fun trayIconIsNeverASticker() {
        val names = listOf("tray.png", "sticker_1.webp", "sticker_2.webp")
        assertEquals(listOf("sticker_1.webp", "sticker_2.webp"), WaStickersFile.stickerEntries(names))
    }

    @Test fun lonePngBesideWebpsIsTheTray() {
        val names = listOf("cover.png", "one.webp", "two.webp")
        assertEquals(listOf("one.webp", "two.webp"), WaStickersFile.stickerEntries(names))
    }

    @Test fun anAllPngPackKeepsEveryPicture() {
        val names = listOf("one.png", "two.png")
        assertEquals(names, WaStickersFile.stickerEntries(names))
    }

    @Test fun peekReadsTheHeaderWithoutPictures() {
        val header = WaStickersFile.peek(ByteArrayInputStream(pack(title = "Dogs", author = "Ann")))
        assertNotNull(header)
        assertEquals("Dogs", header!!.title)
        assertEquals("Ann", header.author)
        assertEquals(2, header.stickerCount)
    }

    @Test fun ownManifestArchiveIsNotAWhatsAppPack() {
        val bytes = zip(
            mapOf(
                "pack.json" to """{"format":"wmkeyboard-stickers","version":1,"pack":{"name":"Own"}}""".toByteArray(),
                "title.txt" to "Own".toByteArray(),
                "a.webp" to byteArrayOf(1),
            )
        )
        assertNull(WaStickersFile.peek(ByteArrayInputStream(bytes)))
        assertEquals(
            StickerImportResult.NotAStickerPack,
            WaStickersFile.import(ByteArrayInputStream(bytes), store, defaultName = "Own", normalize = normalize),
        )
    }

    @Test fun anEmptyArchiveIsNotAPack() {
        assertEquals(
            StickerImportResult.NotAStickerPack,
            WaStickersFile.import(ByteArrayInputStream(ByteArray(0)), store, defaultName = "Empty", normalize = normalize),
        )
    }

    @Test fun textOnlyArchiveHasNoStickers() {
        val bytes = zip(mapOf("title.txt" to "Only title".toByteArray()))
        val result = WaStickersFile.import(ByteArrayInputStream(bytes), store, defaultName = "Empty", normalize = normalize)
        assertTrue(result is StickerImportResult.NoStickers)
        assertFalse((result as StickerImportResult.NoStickers).repairs.isEmpty())
    }
}
