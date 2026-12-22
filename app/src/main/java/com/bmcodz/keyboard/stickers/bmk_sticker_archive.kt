/*
 * BM Keyboard - sticker archive unpacking
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers

import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * The single path every sticker archive goes through: the app's own `.wmstickers` reader and the
 * WhatsApp `.wastickers` reader both call this.
 *
 * Entries are written into a staging folder under names this object picks (`e1.bin`, `e2.bin`, …).
 * The archive's own names survive only as map keys, for looking an entry up later; they are never
 * used to build a path, so a `../` entry or a manifest pointing outside the pack cannot escape the
 * folder. The few small text entries a format keys off (a manifest, a title) are kept in memory.
 */
internal object StickerArchive {

    /**
     * An archive spilled into a staging folder.
     *
     * [files] maps an entry name to its staged file, in the order the archive listed them. [texts]
     * holds the entries named in the `texts` argument, keyed by the name that was asked for. [read]
     * is false when reading threw partway through: whatever had landed by then is still here.
     */
    class Unpacked(
        val files: Map<String, File>,
        val texts: Map<String, String>,
        val read: Boolean,
    )

    /**
     * Spills every entry of [input] into [staging].
     *
     * [texts] names the entries to keep as text rather than on disk. They are matched on the
     * entry's file name, ignoring case, so an archive with a folder in it (`pack/title.txt`) reads
     * the same as a flat one. An entry larger than [StickerLimits.MAX_SOURCE_BYTES] is dropped, and
     * once the archive as a whole passes [StickerLimits.MAX_ARCHIVE_BYTES] the rest is left unread.
     */
    fun unpack(input: InputStream, staging: File, texts: Set<String> = emptySet()): Unpacked {
        val staged = LinkedHashMap<String, File>()
        val kept = HashMap<String, String>()
        val wanted = texts.associateBy { it.lowercase() }
        var index = 0
        var total = 0L
        val read = try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    index++
                    if (index > StickerLimits.MAX_ARCHIVE_ENTRIES) break

                    val asText = wanted[tailOf(entry.name).lowercase()]
                    if (asText != null) {
                        kept[asText] = readText(zip)
                        continue
                    }

                    val target = File(staging, "e$index.bin")
                    val written = spill(zip, target, total)
                    total += written.coerceAtLeast(0)
                    when {
                        written < 0 -> { target.delete(); break }
                        written > StickerLimits.MAX_SOURCE_BYTES -> target.delete()
                        else -> staged[entry.name] = target
                    }
                }
            }
            true
        } catch (_: Exception) {
            false
        }
        return Unpacked(staged, kept, read)
    }

    /** The last part of an entry name: `stickers/a.webp` and `stickers\a.webp` both give `a.webp`. */
    fun tailOf(name: String): String = name.substringAfterLast('/').substringAfterLast('\\')

    /** Reads an entry that is text, capped so a bloated one cannot exhaust memory. */
    private fun readText(zip: ZipInputStream): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        val cap = StickerLimits.MAX_ARCHIVE_TEXT_BYTES
        while (out.size() < cap) {
            val want = minOf(buffer.size, cap - out.size())
            val n = zip.read(buffer, 0, want)
            if (n <= 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray().decodeToString()
    }

    /**
     * Copies one entry into [target], returning the bytes written, or -1 when the archive has gone
     * past [StickerLimits.MAX_ARCHIVE_BYTES] — at which point there is nothing left worth reading.
     */
    private fun spill(zip: ZipInputStream, target: File, soFar: Long): Long {
        var written = 0L
        var tooBig = false
        target.outputStream().buffered().use { sink ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = zip.read(buffer)
                if (n <= 0) break
                written += n
                if (soFar + written > StickerLimits.MAX_ARCHIVE_BYTES) {
                    tooBig = true
                    break
                }
                if (written > StickerLimits.MAX_SOURCE_BYTES) break
                sink.write(buffer, 0, n)
            }
        }
        return if (tooBig) -1 else written
    }
}
