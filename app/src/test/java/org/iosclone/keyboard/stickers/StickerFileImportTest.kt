package org.iosclone.keyboard.stickers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class StickerFileImportTest {

    private lateinit var context: Context
    private lateinit var dir: File
    private lateinit var store: StickerPackStore

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        dir = Files.createTempDirectory("bmk-sticker-file-test").toFile()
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

    private fun png(width: Int = 96, height: Int = 96): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        bitmap.setPixel(width / 2, height / 2, Color.GREEN)
        val out = ByteArrayOutputStream()
        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        bitmap.recycle()
        return out.toByteArray()
    }

    private fun uriOf(bytes: ByteArray): Uri {
        val file = File(dir, "picked.bin")
        file.writeBytes(bytes)
        return Uri.fromFile(file)
    }

    @Test fun importsAWhatsAppPack() {
        val bytes = zip(
            mapOf(
                "title.txt" to "Cats".toByteArray(),
                "tray.png" to png(32, 32),
                "sticker_1.png" to png(),
            )
        )
        val result = StickerFileImport.import(context, uriOf(bytes), store, "Picked")
        assertTrue(result is StickerImportResult.Imported)
        val pack = (result as StickerImportResult.Imported).pack
        assertEquals("Cats", pack.name)
        assertEquals(1, pack.stickers.size)
        assertEquals(StickerFormat.WEBP, pack.stickers.single().format)
    }

    @Test fun importsAnOwnPack() {
        val manifest = """{"format":"${StickerPackArchive.FORMAT}","version":1,""" +
            """"pack":{"name":"Dogs"},"stickers":[{"fileName":"a.png","mime":"image/png","name":"woof"}]}"""
        val bytes = zip(
            mapOf(
                "pack.json" to manifest.toByteArray(),
                "a.png" to png(),
            )
        )
        val result = StickerFileImport.import(context, uriOf(bytes), store, "Picked")
        assertTrue(result is StickerImportResult.Imported)
        val pack = (result as StickerImportResult.Imported).pack
        assertEquals("Dogs", pack.name)
        assertEquals("woof", pack.stickers.single().name)
    }

    @Test fun junkIsNotAPack() {
        val result = StickerFileImport.import(context, uriOf(byteArrayOf(1, 2, 3)), store, "Picked")
        assertEquals(StickerImportResult.NotAStickerPack, result)
    }

    @Test fun readCappedRefusesAFileOverTheLimit() {
        val bytes = ByteArray(4096) { 1 }
        val uri = uriOf(bytes)
        assertEquals(4096, StickerFileImport.readCapped(context, uri, 4096)?.size)
        assertNull(StickerFileImport.readCapped(context, uri, 4095))
    }
}
