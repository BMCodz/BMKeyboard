package org.iosclone.keyboard.stickers

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class AesGcmCipherTest {

    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()

    private fun cipher() = AesGcmCipher { key }

    @Test fun roundTripsWithAssociatedData() {
        val cipher = cipher()
        val plain = "123456:ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghij".toByteArray()
        val aad = "telegram".toByteArray()
        val encrypted = cipher.encrypt(plain, aad)
        assertArrayEquals(plain, cipher.decrypt(encrypted, aad))
    }

    @Test fun rejectsWrongAssociatedDataAndTampering() {
        val cipher = cipher()
        val encrypted = cipher.encrypt("secret".toByteArray(), "a".toByteArray())
        assertNull(cipher.decrypt(encrypted, "b".toByteArray()))

        val tampered = encrypted.copyOf()
        tampered[tampered.lastIndex] = (tampered.last().toInt() xor 1).toByte()
        assertNull(cipher.decrypt(tampered, "a".toByteArray()))
    }

    @Test fun rejectsTooShortPayloads() {
        assertNull(cipher().decrypt(ByteArray(0)))
        assertNull(cipher().decrypt(byteArrayOf(1)))
        assertNull(cipher().decrypt(byteArrayOf(1, 20, 1, 2, 3)))
    }
}
