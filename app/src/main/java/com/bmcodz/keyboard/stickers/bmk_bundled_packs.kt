/*
 * BM Keyboard - the sticker packs that ship with the app
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers

import android.content.Context
import com.bmcodz.keyboard.stickers.whatsapp.WaStickersFile
import java.io.ByteArrayInputStream

/**
 * The three packs that come with the app, so the sticker panel is never empty on a new install.
 *
 * They are ordinary `.wastickers` archives in `assets/stickers/`, the same format the file picker
 * imports, and they are installed through the same readers: nothing here is a special case once
 * the bytes are read. The install runs once, on a background thread. The pack ids it produced are
 * remembered so the bar can put these packs last, and the archive names are remembered so a pack
 * the user later deletes is not put back on the next open.
 */
object BMKBundledPacks {

    /** Asset name and the title used if the archive's own `title.txt` is empty, in shown order. */
    val PACKS = listOf(
        "masry-reactions" to "ردود مصرية",
        "sohba-memes" to "ميمز الشلة",
        "kayata-w-dafa" to "كياتة ودفا",
    )

    private const val PREFS = "bm_sticker_prefs"
    private const val KEY_DONE = "bundled_packs_done_v1"
    private const val KEY_IDS = "bundled_packs_ids_v1"

    private val running = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Ids of the packs that came from assets, so the bar can order them last. */
    fun bundledIds(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_IDS, emptySet())?.toSet() ?: emptySet()

    /** True once every bundled archive has been installed or found already present. */
    fun isDone(context: Context): Boolean {
        val done = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_DONE, emptySet())?.size ?: 0
        return done >= PACKS.size
    }

    /**
     * Installs any bundled pack that is not in yet. Cheap to call on every open: it returns at
     * once once they are all in, and never runs twice at the same time. [onDone] is called on the
     * main thread with true only when something was actually added.
     */
    fun ensure(context: Context, onDone: (Boolean) -> Unit = {}) {
        val app = context.applicationContext
        if (isDone(app)) { onDone(false); return }
        if (!running.compareAndSet(false, true)) { onDone(false); return }
        val store = StickerPackStore.get(app)
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        Thread({
            var added = false
            val done = (prefs.getStringSet(KEY_DONE, emptySet()) ?: emptySet()).toMutableSet()
            val ids = (prefs.getStringSet(KEY_IDS, emptySet()) ?: emptySet()).toMutableSet()
            for ((asset, title) in PACKS) {
                if (asset in done) continue
                val bytes = runCatching {
                    app.assets.open("stickers/$asset.wastickers").use { it.readBytes() }
                }.getOrNull() ?: continue
                val result = runCatching {
                    val whatsapp = WaStickersFile.import(
                        input = ByteArrayInputStream(bytes),
                        store = store,
                        defaultName = title,
                        now = System.currentTimeMillis(),
                        source = StickerPack.whatsappSource(),
                    )
                    if (whatsapp is StickerImportResult.NotAStickerPack) {
                        StickerPackArchive.import(
                            input = ByteArrayInputStream(bytes),
                            store = store,
                            defaultName = title,
                            now = System.currentTimeMillis(),
                            sourceOverride = StickerPack.whatsappSource(),
                        )
                    } else whatsapp
                }.getOrNull()
                if (result is StickerImportResult.Imported) {
                    done.add(asset)
                    ids.add(result.pack.id)
                    added = true
                }
            }
            prefs.edit().putStringSet(KEY_DONE, done).putStringSet(KEY_IDS, ids).apply()
            running.set(false)
            handler.post { onDone(added) }
        }, "bmk-bundled-packs").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }
}
