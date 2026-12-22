/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.stickers

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Supplies the AES key; injectable so the cipher can be tested on the JVM. */
internal fun interface SecretKeyProvider {
    fun key(): SecretKey
}

/**
 * AES-256-GCM with a fresh IV per value.
 *
 * The payload is self-describing: `version, ivLength, iv, ciphertext`. GCM's
 * tag is part of the ciphertext, so tampering is detected on decrypt and the
 * caller gets null rather than a corrupted token.
 */
internal class AesGcmCipher(private val keys: SecretKeyProvider) {

    fun encrypt(plaintext: ByteArray, aad: ByteArray? = null): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keys.key())
        aad?.let { cipher.updateAAD(it) }
        val iv = cipher.iv
        require(iv.size <= 255) { "IV too long" }
        val ciphertext = cipher.doFinal(plaintext)
        return ByteArray(2 + iv.size + ciphertext.size).apply {
            this[0] = VERSION
            this[1] = iv.size.toByte()
            iv.copyInto(this, 2)
            ciphertext.copyInto(this, 2 + iv.size)
        }
    }

    fun decrypt(payload: ByteArray, aad: ByteArray? = null): ByteArray? {
        if (payload.size < 2 || payload[0] != VERSION) return null
        val ivSize = payload[1].toInt() and 0xFF
        if (ivSize <= 0 || 2 + ivSize >= payload.size) return null
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keys.key(), GCMParameterSpec(TAG_BITS, payload, 2, ivSize))
            aad?.let { cipher.updateAAD(it) }
            cipher.doFinal(payload, 2 + ivSize, payload.size - 2 - ivSize)
        }.getOrNull()
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val VERSION: Byte = 1
    }
}

/**
 * Tokens for sticker sources (Telegram bot token, repository credentials)
 * encrypted with a key that never leaves the Android Keystore.
 *
 * The reference app kept the Telegram token in DataStore in the clear. This
 * class exists so BMKeyboard does not: the preference file holds only
 * ciphertext, and the key is generated and used inside the Keystore.
 */
class SecureTokenStore private constructor(
    private val prefs: SharedPreferences,
    private val cipher: AesGcmCipher,
) {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE),
        AesGcmCipher(AndroidKeyProvider),
    )

    fun put(name: String, token: String) {
        val encrypted = cipher.encrypt(token.toByteArray(Charsets.UTF_8), name.toByteArray(Charsets.UTF_8))
        prefs.edit().putString(name, Base64.getEncoder().encodeToString(encrypted)).apply()
    }

    fun get(name: String): String? {
        val encoded = prefs.getString(name, null) ?: return null
        val payload = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull() ?: return null
        val plain = cipher.decrypt(payload, name.toByteArray(Charsets.UTF_8)) ?: return null
        return plain.toString(Charsets.UTF_8)
    }

    fun remove(name: String) {
        prefs.edit().remove(name).apply()
    }

    private companion object {
        const val PREFS = "bmk_sticker_secrets"
    }
}

/** The Keystore-backed key, created on first use and reused afterwards. */
private object AndroidKeyProvider : SecretKeyProvider {

    private const val ALIAS = "bmk_sticker_token_key"

    override fun key(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(false)
                .build()
        )
        return generator.generateKey()
    }

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
}
