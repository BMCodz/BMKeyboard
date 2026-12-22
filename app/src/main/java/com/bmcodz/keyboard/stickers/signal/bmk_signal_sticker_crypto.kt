/*
 * BM Keyboard - Signal sticker decryption
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.signal

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Reads what Signal's sticker service serves.
 *
 * Anyone holding a pack link can fetch that pack: the link itself is the key. Each blob is stored
 * encrypted under keys derived from the 32-byte `pack_key` in the link, so the service holds no
 * readable picture.
 *
 * ```
 * blob      = IV(16) ‖ AES-256-CBC/PKCS5(plaintext) ‖ HMAC-SHA256(IV ‖ ciphertext)
 * key bytes = HKDF-SHA256(ikm = pack_key, salt = 32 zero bytes, info = "Sticker Pack", 64)
 *             first 32 = AES key, last 32 = MAC key
 * ```
 *
 * This is the layout Signal's own sticker attachment reader uses. The tag is verified before any
 * decryption happens, and a blob that fails verification returns null instead of throwing: a wrong
 * key, a half-finished download and a tampered file all look the same from here, and none of them
 * is worth an exception at this level.
 */
object SignalStickerCrypto {

    /** Hex characters in a `pack_id`: 16 bytes. */
    const val PACK_ID_LENGTH = 32

    /** Hex characters in a `pack_key`: 32 bytes. */
    const val PACK_KEY_LENGTH = 64

    private const val BLOCK = 16
    private const val KEY = 32
    private const val MAC = 32
    private const val HMAC = "HmacSHA256"
    private const val HEX_RADIX = 16
    private val INFO = "Sticker Pack".toByteArray(Charsets.US_ASCII)

    /** [value] trimmed and lowercased when it is exactly [length] hex characters, otherwise null. */
    fun hexOrNull(value: String, length: Int): String? {
        val text = value.trim().lowercase()
        if (text.length != length) return null
        for (c in text) {
            val hex = c in '0'..'9' || c in 'a'..'f'
            if (!hex) return null
        }
        return text
    }

    fun packIdOrNull(value: String): String? = hexOrNull(value, PACK_ID_LENGTH)

    fun packKeyOrNull(value: String): String? = hexOrNull(value, PACK_KEY_LENGTH)

    /**
     * The plaintext inside [blob], or null when [packKeyHex] is not a pack key or the blob does not
     * verify under it.
     */
    fun decrypt(blob: ByteArray, packKeyHex: String): ByteArray? {
        val key = packKeyOrNull(packKeyHex)?.let(::unhex) ?: return null
        // Room for the IV, one cipher block, and the tag; anything shorter is not a blob.
        if (blob.size < BLOCK * 2 + MAC) return null
        val material = hkdf(key, ByteArray(KEY), INFO, KEY + MAC)
        val aesKey = material.copyOfRange(0, KEY)
        val macKey = material.copyOfRange(KEY, KEY + MAC)

        val body = blob.size - MAC
        val check = Mac.getInstance(HMAC).apply { init(SecretKeySpec(macKey, HMAC)) }
        check.update(blob, 0, body)
        val tag = blob.copyOfRange(body, blob.size)
        if (!MessageDigest.isEqual(check.doFinal(), tag)) return null

        return runCatching {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), IvParameterSpec(blob, 0, BLOCK))
            cipher.doFinal(blob, BLOCK, body - BLOCK)
        }.getOrNull()
    }

    /** RFC 5869 over SHA-256. An empty [salt] means 32 zero bytes. */
    fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prk = hmac(if (salt.isEmpty()) ByteArray(KEY) else salt, ikm)
        val blockSize = KEY
        val blocks = (length + blockSize - 1) / blockSize
        val stream = ByteArray(blocks * blockSize)
        var previous = ByteArray(0)
        for (index in 1..blocks) {
            previous = hmac(prk, previous + info + index.toByte())
            previous.copyInto(stream, (index - 1) * blockSize)
        }
        return stream.copyOf(length)
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance(HMAC)
        mac.init(SecretKeySpec(key, HMAC))
        return mac.doFinal(data)
    }

    private fun unhex(hex: String): ByteArray = ByteArray(hex.length / 2) { i ->
        val high = Character.digit(hex[i * 2], HEX_RADIX)
        val low = Character.digit(hex[i * 2 + 1], HEX_RADIX)
        ((high shl 4) or low).toByte()
    }
}
