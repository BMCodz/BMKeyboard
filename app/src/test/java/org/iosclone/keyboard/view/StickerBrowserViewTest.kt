package org.iosclone.keyboard.view

import android.content.Context
import org.iosclone.keyboard.stickers.ProcessedSticker
import org.iosclone.keyboard.stickers.StickerFormat
import org.iosclone.keyboard.stickers.StickerPackStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StickerBrowserViewTest {

    private lateinit var context: Context
    private lateinit var dir: File
    private lateinit var store: StickerPackStore

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        dir = Files.createTempDirectory("bmk-sticker-browser-test").toFile()
        store = StickerPackStore.get(context)
        store.attach(dir)
    }

    @After fun tearDown() {
        store.attach(null)
        dir.deleteRecursively()
    }

    private fun sticker(name: String) = ProcessedSticker(
        bytes = byteArrayOf(1, 2, 3, 4),
        mime = StickerFormat.WEBP.mime,
        format = StickerFormat.WEBP,
        animated = false,
        aspectRatio = 1f,
    )

    private fun pack(name: String, stickers: Int): String {
        val pack = store.createPack(name)!!
        repeat(stickers) { i ->
            store.addSticker(pack.id, sticker("$name $i"), name = "$name $i")
        }
        return pack.id
    }

    @Test fun showsTheFirstPackAndItsStickers() {
        val cats = pack("Cats", 3)
        pack("Dogs", 2)
        val view = StickerBrowserView(context)
        view.refresh()
        assertEquals(cats, view.selectedPackForTest()?.id)
        assertEquals(3, view.stickerCountForTest())
    }

    @Test fun selectingAPackSwapsTheGrid() {
        pack("Cats", 3)
        val dogs = pack("Dogs", 2)
        val view = StickerBrowserView(context)
        view.selectPackForTest(dogs)
        assertEquals(dogs, view.selectedPackForTest()?.id)
        assertEquals(2, view.stickerCountForTest())
    }

    @Test fun anEmptyStoreShowsNoPackAndNoStickers() {
        val view = StickerBrowserView(context)
        view.refresh()
        assertNull(view.selectedPackForTest())
        assertEquals(0, view.stickerCountForTest())
    }

    @Test fun refreshKeepsTheSelectedPackWhenItStillExists() {
        pack("Cats", 1)
        val dogs = pack("Dogs", 2)
        val view = StickerBrowserView(context)
        view.selectPackForTest(dogs)
        view.refresh()
        assertEquals(dogs, view.selectedPackForTest()?.id)
        assertEquals(2, view.stickerCountForTest())
    }

    @Test fun deletingTheSelectedPackFallsBackToTheFirstOne() {
        val cats = pack("Cats", 1)
        val dogs = pack("Dogs", 2)
        val view = StickerBrowserView(context)
        view.selectPackForTest(dogs)
        store.deletePack(dogs)
        view.refresh()
        assertEquals(cats, view.selectedPackForTest()?.id)
        assertEquals(1, view.stickerCountForTest())
    }}
