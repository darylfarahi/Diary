package com.ex.diary.data

import android.content.Context
import android.util.Base64
import java.security.GeneralSecurityException
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

class PasswordStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasPassword(): Boolean = prefs.contains(KEY_WRAPPED)

    fun create(password: CharArray): SecretKey {
        val salt = DiaryCrypto.randomBytes(SALT_BYTES)
        val master = DiaryCrypto.randomBytes(MASTER_BYTES)
        val passwordKey = DiaryCrypto.deriveKey(password, salt, ITERATIONS)
        val wrapped = DiaryCrypto.encrypt(passwordKey, master)
        val saved = prefs.edit()
            .putString(KEY_SALT, encode(salt))
            .putInt(KEY_ITERATIONS, ITERATIONS)
            .putString(KEY_WRAPPED, encode(wrapped))
            .commit()
        check(saved) { "Kata sandi gagal disimpan" }
        return SecretKeySpec(master, "AES")
    }

    fun unlock(password: CharArray): SecretKey? {
        val salt = decode(prefs.getString(KEY_SALT, null) ?: return null)
        val wrapped = decode(prefs.getString(KEY_WRAPPED, null) ?: return null)
        val iterations = prefs.getInt(KEY_ITERATIONS, ITERATIONS)
        val passwordKey = DiaryCrypto.deriveKey(password, salt, iterations)
        return try {
            SecretKeySpec(DiaryCrypto.decrypt(passwordKey, wrapped), "AES")
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    fun changePassword(master: SecretKey, newPassword: CharArray) {
        val salt = DiaryCrypto.randomBytes(SALT_BYTES)
        val passwordKey = DiaryCrypto.deriveKey(newPassword, salt, ITERATIONS)
        val wrapped = DiaryCrypto.encrypt(passwordKey, master.encoded)
        val saved = prefs.edit()
            .putString(KEY_SALT, encode(salt))
            .putInt(KEY_ITERATIONS, ITERATIONS)
            .putString(KEY_WRAPPED, encode(wrapped))
            .commit()
        check(saved) { "Kata sandi gagal disimpan" }
    }

    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decode(value: String): ByteArray = Base64.decode(value, Base64.NO_WRAP)

    private companion object {
        const val PREFS_NAME = "diary_lock"
        const val KEY_SALT = "salt"
        const val KEY_ITERATIONS = "iterations"
        const val KEY_WRAPPED = "wrapped_key"
        const val ITERATIONS = 120_000
        const val SALT_BYTES = 16
        const val MASTER_BYTES = 32
    }
}
