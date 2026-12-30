package com.yoke.gainful.feature.account.validation

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OtpAutoSubmitGuardTest {
    @Test
    fun `incomplete codes never auto submit`() {
        val guard = OtpAutoSubmitGuard()

        assertFalse(guard.shouldAutoSubmit("challenge-1", "12345"))
        assertFalse(guard.shouldAutoSubmit("challenge-1", ""))
    }

    @Test
    fun `the same challenge and code auto submits once`() {
        val guard = OtpAutoSubmitGuard()

        assertTrue(guard.shouldAutoSubmit("challenge-1", "123456"))
        guard.markSubmitted("challenge-1", "123456")
        assertFalse(guard.shouldAutoSubmit("challenge-1", "123456"))
    }

    @Test
    fun `a different code or challenge can auto submit again`() {
        val guard = OtpAutoSubmitGuard()
        guard.markSubmitted("challenge-1", "123456")

        assertTrue(guard.shouldAutoSubmit("challenge-1", "654321"))
        assertTrue(guard.shouldAutoSubmit("challenge-2", "123456"))
    }

    @Test
    fun `shortening the code resets the submitted record`() {
        val guard = OtpAutoSubmitGuard()
        guard.markSubmitted("challenge-1", "123456")

        guard.onCodeChanged("12345")

        assertTrue(guard.shouldAutoSubmit("challenge-1", "123456"))
    }

    @Test
    fun `reset clears the submitted record`() {
        val guard = OtpAutoSubmitGuard()
        guard.markSubmitted("challenge-1", "123456")

        guard.reset()

        assertTrue(guard.shouldAutoSubmit("challenge-1", "123456"))
    }
}
