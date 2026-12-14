package org.iosclone.keyboard.stickers

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StickerPackStoreTest {

    private lateinit var dir: File
    private lateinit var store: StickerPackStore

    @Before fun setUp() {
        dir = Files.createTempDirectory("bmk-stickers-test").toFile()
        store = StickerPackStore(dir)
    }

    @After fun tearDown() {
        dir.deleteRecursively()
    }

    private fun sticker(bytes: ByteArray = byteArrayOf(1, 2, 3)) = ProcessedSticker(
        bytes = bytes,
        mime = StickerFormat.WEBP.mime,
        format = StickerFormat.WEBP,
        animated = false,
        aspectRatio = 1f,
    )

    @Test fun createsPackAndAddsSticker() {
        val pack = store.createPack("Cats")!!
        val result = store.addSticker(pack.id, sticker(), name = "grumpy", keywords = listOf("cat", "😾"))
        assertTrue(result is StickerAddResult.Added)
        val added = (result as StickerAddResult.Added).sticker
        assertEquals("image/webp", added.mime)
        assertEquals(StickerFormat.WEBP, added.format)
        assertEquals("grumpy", added.name)
        assertEquals(listOf("cat", "😾"), added.keywords)
        assertTrue(store.fileFor(pack.id, added)!!.isFile)
        assertEquals(listOf(pack.id), store.packs().map { it.id })
    }

    @Test fun persistsAndReloadsAllFormats() {
        val pack = store.createPack("Formats")!!
        val formats = listOf(
            StickerFormat.WEBP,
            StickerFormat.ANIMATED_WEBP,
            StickerFormat.GIF,
            StickerFormat.APNG,
            StickerFormat.TGS,
            StickerFormat.WEBM,
        )
        for (format in formats) {
            val result = store.addSticker(
                pack.id,
                ProcessedSticker(byteArrayOf(1), format.mime, format, format.animated, 1f),
                name = format.name,
            )
            assertTrue(result is StickerAddResult.Added)
        }

        val reloaded = StickerPackStore(dir)
        val stickers = reloaded.pack(pack.id)!!.stickers
        assertEquals(formats, stickers.map { it.format })
        assertEquals(formats.map { it.name }, stickers.map { it.name })
        assertEquals(".tgs", stickers.first { it.format == StickerFormat.TGS }.fileName.takeLast(4))
        assertEquals(".webm", stickers.first { it.format == StickerFormat.WEBM }.fileName.takeLast(5))
    }

    @Test fun enforcesPackLimit() {
        repeat(StickerPackStore.MAX_PACKS) { assertNotNull(store.createPack("pack $it")) }
        assertNull(store.createPack("one too many"))
        assertEquals(StickerPackStore.MAX_PACKS, store.packs().size)
    }

    @Test fun enforcesStickerLimit() {
        val pack = store.createPack("Full")!!
        repeat(StickerPackStore.MAX_STICKERS_PER_PACK) {
            assertTrue(store.addSticker(pack.id, sticker()) is StickerAddResult.Added)
        }
        assertEquals(StickerAddResult.PackFull, store.addSticker(pack.id, sticker()))
    }

    @Test fun stateTokenChangesAfterAMutation() {
        val before = store.stateToken()
        store.createPack("Token")
        assertTrue(store.stateToken() != before)
        val other = StickerPackStore(dir)
        assertTrue(other.reloadIfChanged() || other.packs().isNotEmpty())
    }

    @Test fun reconcileDropsMissingFilesAndOrphanFiles() {
        val pack = store.createPack("Reconcile")!!
        val first = (store.addSticker(pack.id, sticker()) as StickerAddResult.Added).sticker
        val second = (store.addSticker(pack.id, sticker()) as StickerAddResult.Added).sticker
        store.fileFor(pack.id, first)!!.delete()
        val orphan = File(store.packDir(pack.id), "orphan.webp").apply { writeBytes(byteArrayOf(9)) }

        val reloaded = StickerPackStore(dir)
        val stickers = reloaded.pack(pack.id)!!.stickers
        assertEquals(listOf(second.id), stickers.map { it.id })
        assertFalse(orphan.exists())
    }

    @Test fun deletingAPackDeletesItsDirectory() {
        val pack = store.createPack("Gone")!!
        store.addSticker(pack.id, sticker())
        val packDir = store.packDir(pack.id)!!
        assertTrue(packDir.isDirectory)
        store.deletePack(pack.id)
        assertFalse(packDir.exists())
        assertNull(store.pack(pack.id))
    }

    @Test fun malformedManifestDoesNotLeaveAPartialStoreOrDeleteFiles() {
        val pack = store.createPack("Unreadable")!!
        store.addSticker(pack.id, sticker())
        val manifest = File(dir, "packs.json")
        manifest.writeText(manifest.readText().take(manifest.readText().length / 2))

        val reloaded = StickerPackStore(dir)
        assertTrue(reloaded.packs().isEmpty())
        // A bad read must not authorize reconcile to sweep the directories.
        assertTrue(File(dir, pack.id).isDirectory)
    }

    @Test fun stickerFileNamesAreDerivedAndCannotEscape() {
        val name = StickerPackStore.fileNameFor("abc", StickerFormat.WEBM)
        assertEquals("abc.webm", name)
        assertFalse(name.contains('/'))
        assertFalse(name.contains('\\'))
        val next = StickerPackStore.nextFileName("abc.webp", "abc", StickerFormat.WEBP)
        assertEquals("abc_1.webp", next)
    }
}
