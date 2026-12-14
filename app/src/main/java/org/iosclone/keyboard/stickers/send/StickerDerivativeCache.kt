/*
 * BMKeyboard - sticker sending
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.stickers.send

import android.content.Context
import org.iosclone.keyboard.stickers.media.AnimatedWebpToGif
import java.io.File

/**
 * Derivative copies made for sending: the 512×512 square WhatsApp requires and
 * the GIF an animated WebP becomes where WhatsApp's type is not on offer.
 *
 * Everything lives in `cacheDir/stickers/derived/`, never in the pack
 * directory. The original file is what the store owns and what every other app
 * receives; deleting the cache loses nothing. The name carries the source's
 * last-modified time, so an edited or replaced sticker never reuses a stale
 * derivative.
 */
object StickerDerivativeCache {

    private const val DIR = "stickers/derived"

    /** Past this much cached, the oldest derivatives are dropped. */
    private const val MAX_BYTES = 24L * 1024 * 1024

    /**
     * [file] as a 512×512 still WebP, or null when it needs nothing doing or
     * cannot be made into one. Blocking; call off the main thread.
     */
    fun square(context: Context, file: File): File? = runCatching {
        val dir = cacheDir(context)
        val target = File(dir, "${file.nameWithoutExtension}_${file.lastModified()}_square.webp")
        if (target.isFile && target.length() > 0L) return target
        val bytes = StickerSquareCopy.make(file.readBytes()) ?: return null
        writeAtomically(target, bytes)
    }.getOrNull()

    /**
     * [file] as an animated GIF, or null when it is not an animated WebP or
     * the conversion fails. Blocking.
     */
    fun gif(context: Context, file: File): File? = runCatching {
        val dir = cacheDir(context)
        val target = File(dir, "${file.nameWithoutExtension}_${file.lastModified()}_${AnimatedWebpToGif.MAX_SIDE}.gif")
        if (target.isFile && target.length() > 0L) return target
        val part = File(dir, target.name + ".part")
        val ok = AnimatedWebpToGif.transcode(file, part)
        if (ok && part.renameTo(target)) target else null.also { part.delete() }
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.cacheDir, DIR).deleteRecursively() }
    }

    private fun cacheDir(context: Context): File =
        File(context.cacheDir, DIR).apply {
            mkdirs()
            trim(this)
        }

    private fun writeAtomically(target: File, bytes: ByteArray): File? = runCatching {
        val part = File(target.parentFile, target.name + ".part")
        part.writeBytes(bytes)
        if (part.renameTo(target)) {
            target
        } else {
            target.delete()
            if (part.renameTo(target)) target else null.also { part.delete() }
        }
    }.getOrNull()

    private fun trim(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_BYTES) return
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= MAX_BYTES) break
            total -= file.length()
            file.delete()
        }
    }
}
