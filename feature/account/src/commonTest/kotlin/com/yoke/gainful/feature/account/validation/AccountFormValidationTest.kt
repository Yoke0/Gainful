package com.yoke.gainful.feature.account.validation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccountFormValidationTest {
    @Test
    fun `login identifier only requires a non-blank value`() {
        assertEquals(AccountFieldError.Required, AccountFormValidation.loginIdentifier(""))
        assertEquals(AccountFieldError.Required, AccountFormValidation.loginIdentifier("   "))
        assertNull(AccountFormValidation.loginIdentifier("legacy user"))
        assertNull(AccountFormValidation.loginIdentifier("not-an-email"))
        assertNull(AccountFormValidation.loginIdentifier("a".repeat(100)))
    }

    @Test
    fun `login password requires a value and rejects overlong passwords`() {
        assertEquals(AccountFieldError.Required, AccountFormValidation.loginPassword(""))
        assertNull(AccountFormValidation.loginPassword("        "))
        assertNull(AccountFormValidation.loginPassword("a".repeat(128)))
        assertEquals(
            AccountFieldError.PasswordTooLong,
            AccountFormValidation.loginPassword("a".repeat(129)),
        )
    }

    @Test
    fun `registration username requires a value and validates the format`() {
        assertEquals(AccountFieldError.Required, AccountFormValidation.registrationUsername(""))
        assertEquals(AccountFieldError.Required, AccountFormValidation.registrationUsername("  "))
        assertEquals(AccountFieldError.UsernameInvalid, AccountFormValidation.registrationUsername("a"))
        assertEquals(AccountFieldError.UsernameInvalid, AccountFormValidation.registrationUsername("bad name"))
        assertNull(AccountFormValidation.registrationUsername("test_user-1"))
        assertEquals(
            AccountFieldError.UsernameInvalid,
            AccountFormValidation.registrationUsername("测试_user"),
        )
    }

    @Test
    fun `email requires a value and validates the format`() {
        assertEquals(AccountFieldError.Required, AccountFormValidation.email(""))
        assertEquals(AccountFieldError.Required, AccountFormValidation.email("   "))
        assertEquals(AccountFieldError.EmailInvalid, AccountFormValidation.email("not-an-email"))
        assertNull(AccountFormValidation.email("test@test.com"))
        assertNull(AccountFormValidation.email("  Test@Example.COM  "))
    }

    @Test
    fun `new email rejects the current email after normalization`() {
        assertEquals(
            AccountFieldError.EmailSameAsCurrent,
            AccountFormValidation.newEmail(" Test@Test.com ", "test@test.com"),
        )
        assertNull(AccountFormValidation.newEmail("new@test.com", "test@test.com"))
        assertEquals(AccountFieldError.Required, AccountFormValidation.newEmail("", "test@test.com"))
        assertEquals(
            AccountFieldError.EmailInvalid,
            AccountFormValidation.newEmail("bad", "test@test.com"),
        )
    }

    @Test
    fun `current password requires a value and rejects overlong passwords`() {
        assertEquals(AccountFieldError.Required, AccountFormValidation.currentPassword(""))
        assertNull(AccountFormValidation.currentPassword("        "))
        assertNull(AccountFormValidation.currentPassword("a".repeat(128)))
        assertEquals(
            AccountFieldError.PasswordTooLong,
            AccountFormValidation.currentPassword("a".repeat(129)),
        )
    }

    @Test
    fun `new password checks the registration bounds`() {
        assertEquals(AccountFieldError.PasswordTooShort, AccountFormValidation.newPassword(""))
        assertEquals(AccountFieldError.PasswordTooShort, AccountFormValidation.newPassword("1234567"))
        assertNull(AccountFormValidation.newPassword("12345678"))
        assertNull(AccountFormValidation.newPassword("a".repeat(128)))
        assertEquals(
            AccountFieldError.PasswordTooLong,
            AccountFormValidation.newPassword("a".repeat(129)),
        )
    }

    @Test
    fun `change password rejects the current password only when the new value is otherwise valid`() {
        assertEquals(
            AccountFieldError.PasswordSameAsCurrent,
            AccountFormValidation.newPasswordForChange("12345678", "12345678"),
        )
        assertNull(AccountFormValidation.newPasswordForChange("123456789", "12345678"))
        assertEquals(
            AccountFieldError.PasswordTooShort,
            AccountFormValidation.newPasswordForChange("short", "short"),
        )
    }

    @Test
    fun `confirmation is silent when both fields are empty`() {
        assertNull(AccountFormValidation.confirmPassword("", ""))
        assertEquals(AccountFieldError.Required, AccountFormValidation.confirmPassword("12345678", ""))
        assertEquals(
            AccountFieldError.PasswordMismatch,
            AccountFormValidation.confirmPassword("12345678", "12345679"),
        )
        assertNull(AccountFormValidation.confirmPassword("12345678", "12345678"))
    }

    @Test
    fun `agreement requires acceptance`() {
        assertEquals(AccountFieldError.Required, AccountFormValidation.agreement(false))
        assertNull(AccountFormValidation.agreement(true))
    }
}
