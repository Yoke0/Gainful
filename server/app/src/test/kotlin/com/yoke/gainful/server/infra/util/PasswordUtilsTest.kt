package com.yoke.gainful.server.infra.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PasswordUtilsTest {
    private val passwordUtils = PasswordUtils(1_000)

    @Test
    fun `hashPassword returns PBKDF2 format with configured iterations`() {
        val hash = passwordUtils.hashPassword("12345678")
        val parts = hash.split(":")

        assertEquals(3, parts.size)
        assertEquals(1_000, parts[0].toInt())
    }

    @Test
    fun `default PBKDF2 iterations follow the hardening plan`() {
        assertEquals(600_000, PasswordUtils.DEFAULT_ITERATIONS)
    }

    @Test
    fun `verifyPassword with correct password returns true`() {
        val hash = passwordUtils.hashPassword("12345678")
        assertTrue(passwordUtils.verifyPassword("12345678", hash))
    }

    @Test
    fun `verifyPassword with wrong password returns false`() {
        val hash = passwordUtils.hashPassword("12345678")
        assertFalse(passwordUtils.verifyPassword("wrong", hash))
    }

    @Test
    fun `hashPassword produces different hashes for same input`() {
        val hash1 = passwordUtils.hashPassword("12345678")
        val hash2 = passwordUtils.hashPassword("12345678")
        assertNotEquals(hash1, hash2)
    }

    @Test
    fun `legacy lower iteration hashes remain verifiable`() {
        val oldHash = PasswordUtils(100_000).hashPassword("legacy-password")

        assertTrue(PasswordUtils.verifyPassword("legacy-password", oldHash))
        assertEquals(100_000, oldHash.substringBefore(':').toInt())
    }

    @Test
    fun `legacy hash verification still rejects wrong passwords while padding the work factor`() {
        val oldHash = PasswordUtils(1_000).hashPassword("12345678")
        val current = PasswordUtils(2_000)

        assertTrue(current.verifyPassword("12345678", oldHash))
        assertFalse(current.verifyPassword("wrong", oldHash))
    }

    @Test
    fun `needsRehash only for hashes below the configured iterations`() {
        val oldHash = PasswordUtils(1_000).hashPassword("12345678")
        val currentHash = PasswordUtils(2_000).hashPassword("12345678")

        assertTrue(PasswordUtils(2_000).needsRehash(oldHash))
        assertFalse(PasswordUtils(2_000).needsRehash(currentHash))
        assertFalse(PasswordUtils(2_000).needsRehash("not-a-hash"))
    }

    @Test
    fun `dummy verification performs PBKDF2 and always rejects`() {
        assertFalse(passwordUtils.verifyDummy("12345678"))
        assertFalse(passwordUtils.verifyDummy(""))
    }

    @Test
    fun `malformed hashes are rejected`() {
        assertFalse(passwordUtils.verifyPassword("12345678", "not-a-hash"))
        assertFalse(passwordUtils.verifyPassword("12345678", "1000::"))
        assertFalse(passwordUtils.verifyPassword("12345678", "not-a-number:c2FsdA==:aGFzaA=="))
    }
}
