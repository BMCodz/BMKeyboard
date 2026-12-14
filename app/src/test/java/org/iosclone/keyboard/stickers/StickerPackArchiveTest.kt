package org.iosclone.keyboard.stickers

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StickerPackArchiveTest {

    private lateinit var dir: File
    private lateinit var store: StickerPackStore

    private val normalize: (ByteArray) -> ProcessedSticker = { bytes ->
        ProcessedSticker(bytes, "image/webp", StickerFormat.WEBP, false, 1f)
    }

    @Before fun setUp() {
        dir = Files.createTempDirectory("bmk-sticker-archive-test").toFile()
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

    private fun manifest(
        format: String = StickerPackArchive.FORMAT,
        name: String = "Cats",
        stickersJson: String = """[{"fileName":"a.png","mime":"image/png","name":"grumpy","emojis":["cat"]}]""",
        topLevel: Boolean = false,
    ): ByteArray {
        val pack = if (topLevel) """{"name":"$name"}""" else """{"name":"$name","stickers":$stickersJson}"""
        val top = if (topLevel) ""","stickers":$stickersJson""" else ""
        return """{"format":"$format","version":1,"pack":$pack$top}""".toByteArray(Charsets.UTF_8)
    }

    private fun import(bytes: ByteArray) = StickerPackArchive.import(
        ByteArrayInputStream(bytes),
        store,
        defaultName = "Imported",
        normalize = normalize,
    )

    @Test fun importsPackAndKeepsMetadata() {
        val bytes = zip(
            mapOf(
                "pack.json" to manifest(),
                "stickers/a.png" to byteArrayOf(1, 2, 3),
            )
        )
        val result = import(bytes)
        assertTrue(result is StickerImportResult.Imported)
        val pack = (result as StickerImportResult.Imported).pack
        assertEquals("Cats", pack.name)
        assertEquals(1, pack.stickers.size)
        val sticker = pack.stickers.single()
        assertEquals("grumpy", sticker.name)
        assertEquals(listOf("cat"), sticker.keywords)
        assertEquals(StickerFormat.WEBP, sticker.format)
        assertTrue(store.fileFor(pack.id, sticker)!!.isFile)
        assertTrue(store.fileFor(pack.id, sticker)!!.readBytes().contentEquals(byteArrayOf(1, 2, 3)))
    }

    @Test fun acceptsTopLevelStickersAndFileAlias() {
        val json = """{"format":"wmkeyboard-stickers","version":1,"pack":{"name":"Dogs"},""" +
            """"stickers":[{"file":"stickers/b.png","mime":"image/png","name":"woof"}]}"""
        val bytes = zip(
            mapOf(
                "pack.json" to json.toByteArray(Charsets.UTF_8),
                "stickers/b.png" to byteArrayOf(4, 5),
            )
        )
        val result = import(bytes)
        assertTrue(result is StickerImportResult.Imported)
        val pack = (result as StickerImportResult.Imported).pack
        assertEquals("Dogs", pack.name)
        assertEquals("woof", pack.stickers.single().name)
    }

    @Test fun rejectsAnotherFormat() {
        val bytes = zip(
            mapOf(
                "pack.json" to manifest(format = "other-format"),
                "stickers/a.png" to byteArrayOf(1),
            )
        )
        assertEquals(StickerImportResult.NotAStickerPack, import(bytes))
    }

    @Test fun emptyManifestIsNoStickers() {
        val bytes = zip(
            mapOf(
                "pack.json" to manifest(stickersJson = "[]"),
            )
        )
        assertTrue(import(bytes) is StickerImportResult.NoStickers)
    }

    @Test fun writesAndReadsBack() {
        val first = (import(
            zip(
                mapOf(
                    "pack.json" to manifest(),
                    "stickers/a.png" to byteArrayOf(1, 2, 3),
                )
            )
        ) as StickerImportResult.Imported).pack
        val out = ByteArrayOutputStream()
        StickerPackArchive.write(out, first, appVersion = 1, appVersionName = "test") { sticker ->
            store.fileFor(first.id, sticker)
        }
        val second = import(out.toByteArray())
        assertTrue(second is StickerImportResult.Imported)
        assertEquals("Cats (2)", (second as StickerImportResult.Imported).pack.name)
        assertEquals(StickerFormat.WEBP, second.pack.stickers.single().format)
    }

    @Test fun traversalInManifestAndEntryWritesInsideThePackOnly() {
        val json = """{"format":"wmkeyboard-stickers","version":1,"pack":{""" +
            """"name":"Evil","stickers":[{"fileName":"../../evil.webp","mime":"image/webp"}]}}"""
        val bytes = zip(
            mapOf(
                "pack.json" to json.toByteArray(Charsets.UTF_8),
                "../../evil.webp" to byteArrayOf(7, 7, 7),
            )
        )
        val result = import(bytes)
        assertTrue(result is StickerImportResult.Imported)
        val pack = (result as StickerImportResult.Imported).pack
        val sticker = pack.stickers.single()
        assertTrue(sticker.fileName.startsWith("s"))
        assertTrue(store.fileFor(pack.id, sticker)!!.canonicalPath.startsWith(dir.canonicalPath))
        assertFalse(File(dir.parentFile, "evil.webp").exists())
        assertFalse(File(dir, "evil.webp").exists())
    }
}
