package com.yoke.gainful.api.rest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountRulesTest {
    @Test
    fun `registration username allows unicode letters digits underscore and hyphen`() {
        assertTrue(AccountRules.isValidRegistrationUsername("ab"))
        assertTrue(AccountRules.isValidRegistrationUsername("a".repeat(20)))
        assertTrue(AccountRules.isValidRegistrationUsername("张三"))
        assertTrue(AccountRules.isValidRegistrationUsername("user_name-1"))
    }

    @Test
    fun `registration username rejects invalid length whitespace and characters`() {
        listOf(
            "a",
            "a".repeat(21),
            "bad name",
            "bad@name",
            "bad.name",
            "bad\u0000name",
            "emoji\uD83D\uDE00",
        ).forEach { username ->
            assertFalse(AccountRules.isValidRegistrationUsername(username), username)
        }
    }

    @Test
    fun `username and email normalization trims and lowercases`() {
        assertEquals("testuser", AccountRules.normalizeUsername("  TestUser  "))
        assertEquals("test@example.com", AccountRules.normalizeEmail("  Test@Example.COM  "))
    }

    @Test
    fun `nickname normalization trims and validation checks length and controls`() {
        assertEquals("Alice", AccountRules.normalizeNickname("  Alice  "))
        assertTrue(AccountRules.isValidNickname("Alice"))
        assertTrue(AccountRules.isValidNickname("a".repeat(50)))
        assertFalse(AccountRules.isValidNickname(""))
        assertFalse(AccountRules.isValidNickname("   "))
        assertFalse(AccountRules.isValidNickname("a".repeat(51)))
        assertFalse(AccountRules.isValidNickname("Alice\u0000"))
    }

    @Test
    fun `email validation checks length format and controls`() {
        listOf(
            "test@test.com",
            "  User@Example.COM  ",
            "a@b.co",
            "first.last+tag@sub.example.com",
        ).forEach { email ->
            assertTrue(AccountRules.isValidEmail(email), email)
        }

        listOf(
            "not-an-email",
            "a@b",
            "a b@c.com",
            "a@b@c.com",
            "a@b.com".repeat(20),
            "user@example.com\u0000",
            "a,b@example.com",
            "<a@example.com>",
            "a;b@example.com",
            "\"a\"@example.com",
        ).forEach { email ->
            assertFalse(AccountRules.isValidEmail(email), email)
        }
    }

    @Test
    fun `registration and login password bounds differ`() {
        assertFalse(AccountRules.isValidRegistrationPassword("1234567"))
        assertTrue(AccountRules.isValidRegistrationPassword("12345678"))
        assertTrue(AccountRules.isValidRegistrationPassword("a".repeat(128)))
        assertFalse(AccountRules.isValidRegistrationPassword("a".repeat(129)))

        assertTrue(AccountRules.isValidLoginPassword("123456"))
        assertTrue(AccountRules.isValidLoginPassword("a".repeat(128)))
        assertFalse(AccountRules.isValidLoginPassword("a".repeat(129)))
    }
}
