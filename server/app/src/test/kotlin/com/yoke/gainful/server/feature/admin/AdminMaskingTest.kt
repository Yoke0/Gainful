package com.yoke.gainful.server.feature.admin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AdminMaskingTest {
    @Test
    fun `masks emails and null values`() {
        assertEquals("adm••••@test.com", AdminMasking.maskEmail("admin@test.com"))
        assertEquals("••••", AdminMasking.maskEmail(null))
        assertEquals("••••", AdminMasking.maskEmail(" "))
    }

    @Test
    fun `masks IPv4 and IPv6 addresses`() {
        assertEquals("10.24.*.*", AdminMasking.maskIp("10.24.8.16"))
        assertEquals("10.24.*.*", AdminMasking.maskIp("::ffff:10.24.8.16"))
        assertEquals("10.24.*.*", AdminMasking.maskIp("[::ffff:10.24.8.16]"))
        assertEquals("10.24.*.*", AdminMasking.maskIp("::ffff:10.24.8.16%eth0"))
        assertEquals("2001:db8:*", AdminMasking.maskIp("2001:db8:85a3::8a2e:370:7334"))
        assertEquals("2001:db8:*", AdminMasking.maskIp("2001:db8::1%en0"))
        assertEquals("***", AdminMasking.maskIp("localhost"))
        assertNull(AdminMasking.maskIp(null))
        assertNull(AdminMasking.maskIp(""))
    }

    @Test
    fun `sanitizes error text by masking emails and IPs`() {
        val cleaned = AdminMasking.sanitizeError("SMTP 550 failed@example.com from 10.24.8.16\nplease retry")
        assertEquals("SMTP 550 fai••••@example.com from 10.24.*.* please retry", cleaned)
        assertNull(AdminMasking.sanitizeError(null))
        assertNull(AdminMasking.sanitizeError("   "))
    }
}
