package com.yoke.gainful.server.infra.util

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class PasswordUtils(
    val iterations: Int = DEFAULT_ITERATIONS,
) {
    init {
        require(iterations > 0) { "PBKDF2 iterations must be positive (got $iterations)." }
    }

    private val dummyHash = hashPassword(DUMMY_PASSWORD)
    private val dummySalt = ByteArray(SALT_LENGTH).also { SecureRandom().nextBytes(it) }

    fun hashPassword(password: String): String = PasswordUtils.hashPassword(password, iterations)

    fun verifyPassword(password: String, stored: String): Boolean =
        verifyPasswordInternal(password, stored, iterations, dummySalt)

    fun verifyDummy(password: String): Boolean {
        verifyPassword(password, dummyHash)
        return false
    }

    fun needsRehash(stored: String): Boolean {
        val parsed = parseHash(stored) ?: return false
        return parsed.iterations < iterations
    }

    companion object {
        const val DEFAULT_ITERATIONS = 600_000

        private const val KEY_LENGTH = 256
        private const val SALT_LENGTH = 16
        private const val DELIMITER = ":"
        private const val DUMMY_PASSWORD = "gainful-dummy-password"

        fun hashPassword(
            password: String,
            iterations: Int = DEFAULT_ITERATIONS,
        ): String {
            require(iterations > 0) { "PBKDF2 iterations must be positive (got $iterations)." }
            val salt = ByteArray(SALT_LENGTH)
            SecureRandom().nextBytes(salt)
            val hash = derive(password, salt, iterations, KEY_LENGTH)
            return "$iterations$DELIMITER${Base64.getEncoder().encodeToString(salt)}$DELIMITER${Base64.getEncoder().encodeToString(hash)}"
        }

        fun verifyPassword(password: String, stored: String): Boolean =
            verifyPasswordInternal(password, stored, targetIterations = null, paddingSalt = null)

        private fun verifyPasswordInternal(
            password: String,
            stored: String,
            targetIterations: Int?,
            paddingSalt: ByteArray?,
        ): Boolean {
            val parsed = parseHash(stored) ?: return false
            val actual = derive(password, parsed.salt, parsed.iterations, parsed.hash.size * 8)
            val matches = MessageDigest.isEqual(actual, parsed.hash)
            if (
                !matches &&
                targetIterations != null &&
                paddingSalt != null &&
                parsed.iterations < targetIterations
            ) {
                derive(DUMMY_PASSWORD, paddingSalt, targetIterations - parsed.iterations, KEY_LENGTH)
            }
            return matches
        }

        private fun derive(
            password: String,
            salt: ByteArray,
            iterations: Int,
            keyLengthBits: Int,
        ): ByteArray {
            val spec = PBEKeySpec(password.toCharArray(), salt, iterations, keyLengthBits)
            return try {
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        }

        private fun parseHash(stored: String): ParsedHash? {
            val parts = stored.split(DELIMITER)
            if (parts.size != 3) return null
            val iterations = parts[0].toIntOrNull()?.takeIf { it > 0 } ?: return null
            val salt = decodeBase64(parts[1]) ?: return null
            val hash = decodeBase64(parts[2]) ?: return null
            if (salt.isEmpty() || hash.isEmpty()) return null
            return ParsedHash(iterations, salt, hash)
        }

        private fun decodeBase64(value: String): ByteArray? =
            try {
                Base64.getDecoder().decode(value)
            } catch (_: IllegalArgumentException) {
                null
            }

        private data class ParsedHash(
            val iterations: Int,
            val salt: ByteArray,
            val hash: ByteArray,
        )
    }
}
