package org.iosclone.keyboard.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import org.iosclone.keyboard.stickers.StickerPackStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class BMKStickerRepositoryTest {

    private lateinit var context: Context
    private lateinit var dir: File

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        dir = Files.createTempDirectory("bmk-store-stickers-test").toFile()
        StickerPackStore.get(context).attach(dir)
    }

    @After fun tearDown() {
        StickerPackStore.get(context).attach(null)
        dir.deleteRecursively()
    }

    @Test fun parsesADescriptorWithRelativeUrls() {
        val pack = BMKStickerRepository.parseDescriptor(
            """{"id":"cats","name":"Cats","author":"Ann","sizeKb":12,"license":"MIT",
               "tags":["animals","cute"],"fileUrl":"packs/cats.wastickers",
               "previewUrl":"packs/cats.png","description":"Nine lives"}""",
            baseUrl = "https://example.test/store",
            descriptorUrl = "https://example.test/store/stickers/cats.json",
        )
        assertNotNull(pack)
        assertEquals("cats", pack!!.id)
        assertEquals("Cats", pack.name)
        assertEquals("Ann", pack.author)
        assertEquals(12, pack.sizeKb)
        assertEquals("MIT", pack.license)
        assertEquals(listOf("animals", "cute"), pack.tags)
        assertEquals("https://example.test/store/packs/cats.wastickers", pack.fileUrl)
        assertEquals("https://example.test/store/packs/cats.png", pack.previewUrl)
        assertEquals("Nine lives", pack.description)
    }

    @Test fun aDescriptorWithoutAFileIsSkipped() {
        assertEquals(
            null,
            BMKStickerRepository.parseDescriptor(
                """{"name":"Broken"}""",
                baseUrl = "https://example.test/store",
                descriptorUrl = "https://example.test/store/stickers/broken.json",
            ),
        )
        assertEquals(
            null,
            BMKStickerRepository.parseDescriptor(
                "not json",
                baseUrl = "https://example.test/store",
                descriptorUrl = "https://example.test/store/stickers/broken.json",
            ),
        )
    }

    @Test fun fetchesDescriptorsAndDirectArchives() {
        val manifest = BMKManifest(
            baseUrl = "https://example.test/store",
            stickers = listOf("a.json", "direct/b.wastickers"),
        )
        val texts = mapOf(
            "https://example.test/store/a.json" to
                """{"id":"a","name":"Pack A","fileUrl":"packs/a.wastickers"}""",
        )
        val packs = BMKStickerRepository.fetchPacks(manifest) { url ->
            texts[url] ?: error("unexpected fetch $url")
        }.getOrThrow()

        assertEquals(listOf("a", "b"), packs.map { it.id })
        assertEquals("Pack A", packs[0].name)
        assertEquals("https://example.test/store/packs/a.wastickers", packs[0].fileUrl)
        assertEquals("https://example.test/store/direct/b.wastickers", packs[1].fileUrl)
        assertEquals("wastickers", packs[1].fileFormat)
    }

    @Test fun oneBrokenDescriptorDoesNotEmptyTheTab() {
        val manifest = BMKManifest(
            baseUrl = "https://example.test/store",
            stickers = listOf("broken.json", "good.json"),
        )
        val packs = BMKStickerRepository.fetchPacks(manifest) { url ->
            if (url.endsWith("broken.json")) "{" else
                """{"id":"good","name":"Good","fileUrl":"good.wastickers"}"""
        }.getOrThrow()
        assertEquals(listOf("good"), packs.map { it.id })
    }

    @Test fun installsTagsAndUninstallsAPack() {
        val pack = BMKStickerPack(
            id = "cats",
            name = "Cats",
            fileUrl = "https://example.test/cats.wastickers",
            fileFormat = "wastickers",
        )
        val archive = waStickers()
        val result = BMKStickerRepository.install(context, pack) { _, out ->
            out.writeBytes(archive)
        }
        assertTrue(result.isSuccess)
        val installed = result.getOrThrow()
        assertEquals("Cats", installed.name)
        assertEquals(1, installed.stickers.size)
        assertEquals("store:cats", installed.source)
        assertTrue(BMKStickerRepository.isInstalled(context, pack))
        assertEquals(installed.id, BMKStickerRepository.installedPack(context, pack)!!.id)

        BMKStickerRepository.uninstall(context, pack)
        assertFalse(BMKStickerRepository.isInstalled(context, pack))
        assertTrue(StickerPackStore.get(context).isEmpty())
    }

    @Test fun anEmptyDownloadIsAnError() {
        val pack = BMKStickerPack(id = "empty", name = "Empty", fileUrl = "https://example.test/empty.wastickers")
        val result = BMKStickerRepository.install(context, pack) { _, out -> out.writeBytes(ByteArray(0)) }
        assertTrue(result.isFailure)
        assertFalse(BMKStickerRepository.isInstalled(context, pack))
    }

    @Test fun aFileThatIsNotAPackIsAnError() {
        val pack = BMKStickerPack(id = "junk", name = "Junk", fileUrl = "https://example.test/junk.wastickers")
        val result = BMKStickerRepository.install(context, pack) { _, out -> out.writeBytes(byteArrayOf(1, 2, 3)) }
        assertTrue(result.isFailure)
    }

    private fun waStickers(): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            entry("title.txt", "Cats".toByteArray())
            entry("author.txt", "BMCodz".toByteArray())
            entry("tray.png", png(32, 32))
            entry("sticker_1.png", png(96, 96))
        }
        return out.toByteArray()
    }

    private fun png(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        bitmap.setPixel(width / 2, height / 2, Color.RED)
        val out = ByteArrayOutputStream()
        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        bitmap.recycle()
        return out.toByteArray()
    }
}
