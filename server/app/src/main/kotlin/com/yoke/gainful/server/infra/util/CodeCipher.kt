package com.yoke.gainful.server.infra.util

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts short-lived verification codes stored in the email outbox. The outbox
 * must be durable, but the database must not contain a plaintext code.
 */
class CodeCipher(secret: String) {
    private val key =
        SecretKeySpec(
            MessageDigest.getInstance("SHA-256").digest(secret.toByteArray(Charsets.UTF_8)),
            "AES",
        )
    private val random = SecureRandom()

    fun encrypt(value: String): String {
        val nonce = ByteArray(NONCE_LENGTH).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
        val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(nonce + ciphertext)
    }

    fun decrypt(encoded: String): String {
        val bytes = Base64.getDecoder().decode(encoded)
        require(bytes.size > NONCE_LENGTH) { "Invalid encrypted verification code" }
        val nonce = bytes.copyOfRange(0, NONCE_LENGTH)
        val ciphertext = bytes.copyOfRange(NONCE_LENGTH, bytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private companion object {
        private const val NONCE_LENGTH = 12
        private const val TAG_BITS = 128
    }
}
