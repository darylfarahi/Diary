package com.ex.diary.data

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.security.spec.KeySpec
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object DiaryCrypto {
    private const val IV_LENGTH = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec: KeySpec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
            return SecretKeySpec(encoded, "AES")
        } finally {
            if (spec is PBEKeySpec) {
                spec.clearPassword()
            }
        }
    }

    fun randomBytes(size: Int): ByteArray = ByteArray(size).also { SecureRandom().nextBytes(it) }

    fun encrypt(key: SecretKey, plain: ByteArray): ByteArray {
        val iv = randomBytes(IV_LENGTH)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val encrypted = cipher.doFinal(plain)
        return iv + encrypted
    }

    fun decrypt(key: SecretKey, payload: ByteArray): ByteArray {
        if (payload.size <= IV_LENGTH) {
            throw GeneralSecurityException("Payload terlalu pendek")
        }
        val iv = payload.copyOfRange(0, IV_LENGTH)
        val body = payload.copyOfRange(IV_LENGTH, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(body)
    }
}
