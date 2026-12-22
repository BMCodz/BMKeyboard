/*
 * BMKeyboard - the .bmkshortcuts and .bmkwords containers
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 *
 * A shortcuts pack and a word list both used to be plain text, readable and editable by any app on
 * the phone. They are small containers now:
 *
 *   "BMKS" | version byte | the text, XORed against a keystream     (shortcuts, .bmkshortcuts)
 *   "BMKW" | version byte | the same                                (word lists, .bmkwords)
 *
 * One implementation, two headers: the only difference between the two files is the four magic
 * bytes, so there is nothing here to keep in step twice.
 *
 * Be clear about what this is. The key is compiled into the APK, so anyone who takes the app apart
 * can read the file. What it does buy: another app, or a person with a text editor, cannot read or
 * quietly edit a pack; and the app can tell its own file from a plain one at a glance. Plain text
 * files keep importing exactly as before, so nothing already saved stops working.
 */

package com.bmcodz.keyboard.dictionary

object ShortcutFile {
    const val SHORTCUTS = "BMKS"
    const val WORDS = "BMKW"

    private const val VERSION = 1

    // The keystream is a plain 64-bit generator, seeded by a constant. Not a cipher; see above.
    private const val KEY = 0x5D3A7C1EL
    private const val MUL = 6364136223846793005L
    private const val INC = 1442695040888963407L

    // A shortcuts file is a few hundred KB; a word list can be a couple of MB. 4 MB covers both.
    const val MAX_BYTES = 4_000_000
    const val MAX_SHORTCUT_LINES = 60_000
    const val MAX_WORD_LINES = 200_000

    /** What a read found: the lines, whether the container was damaged, and which magic it had. */
    class Read(val lines: List<String>, val damaged: Boolean, val magic: String?)

    /** True when the bytes start with one of our headers, whatever they hold after it. */
    fun magicOf(bytes: ByteArray): String? = when {
        bytes.size >= 5 && matches(bytes, SHORTCUTS) -> SHORTCUTS
        bytes.size >= 5 && matches(bytes, WORDS) -> WORDS
        else -> null
    }

    private fun matches(bytes: ByteArray, magic: String): Boolean {
        val m = magic.toByteArray(Charsets.US_ASCII)
        if (bytes.size < m.size) return false
        for (i in m.indices) if (bytes[i] != m[i]) return false
        return true
    }

    fun encode(lines: List<String>, magic: String = SHORTCUTS): ByteArray {
        val payload = lines.joinToString("\n").toByteArray(Charsets.UTF_8)
        val header = magic.toByteArray(Charsets.US_ASCII)
        val out = ByteArray(header.size + 1 + payload.size)
        for (i in header.indices) out[i] = header[i]
        out[header.size] = VERSION.toByte()
        var state = KEY
        for (i in payload.indices) {
            state = state * MUL + INC
            out[header.size + 1 + i] = (payload[i].toInt() xor (state ushr 33).toInt()).toByte()
        }
        return out
    }

    /** The lines inside a container, or null when the header is ours but the rest will not decode. */
    fun decode(bytes: ByteArray, magic: String = SHORTCUTS): List<String>? {
        if (!matches(bytes, magic)) return null
        val start = magic.length
        if (bytes.size <= start) return null
        if (bytes[start].toInt() != VERSION) return null
        val size = bytes.size - start - 1
        val payload = ByteArray(size)
        var state = KEY
        for (i in 0 until size) {
            state = state * MUL + INC
            payload[i] = (bytes[start + 1 + i].toInt() xor (state ushr 33).toInt()).toByte()
        }
        // A damaged or foreign body decodes to noise, and noise is not text.
        if (!looksLikeText(payload)) return null
        return String(payload, Charsets.UTF_8).split('\n')
    }

    /** Text, not a zip or a photo: no NUL byte, and no run of control characters in the head. */
    fun looksLikeText(bytes: ByteArray): Boolean {
        val head = minOf(bytes.size, 4096)
        if (head == 0) return true
        var odd = 0
        for (i in 0 until head) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false
            if (b < 0x09 || (b in 0x0E..0x1F)) odd++
        }
        return odd * 100 / head < 5
    }

    /**
     * Read a file that may be one of our containers or plain text. Null when it cannot be opened at
     * all; [Read.damaged] is true when the header is ours but the body did not survive.
     *
     * Every part of this is bounded — bytes off the stream, lines, and the shape — because the app
     * can be handed any unknown file by the type-only intent filter.
     */
    fun read(
        context: android.content.Context,
        uri: android.net.Uri,
        maxBytes: Int = MAX_BYTES,
        maxLines: Int = MAX_SHORTCUT_LINES,
    ): Read? {
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val sink = java.io.ByteArrayOutputStream(1 shl 16)
            val buffer = ByteArray(8192)
            var total = 0
            while (total < maxBytes) {
                val read = stream.read(buffer)
                if (read <= 0) break
                sink.write(buffer, 0, read)
                total += read
            }
            sink.toByteArray()
        } ?: return null
        val magic = magicOf(bytes)
        if (magic != null) {
            val lines = decode(bytes, magic)?.take(maxLines)
            return if (lines == null) Read(emptyList(), damaged = true, magic = magic)
            else Read(lines, damaged = false, magic = magic)
        }
        if (!looksLikeText(bytes)) return Read(emptyList(), damaged = false, magic = null)
        val lines = String(bytes, Charsets.UTF_8).split('\n').map { it.removeSuffix("\r") }.take(maxLines)
        return Read(lines, damaged = false, magic = null)
    }
}
