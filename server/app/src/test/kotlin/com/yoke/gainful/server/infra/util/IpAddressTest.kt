package com.yoke.gainful.server.infra.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IpAddressTest {
    @Test
    fun `canonicalizes IPv4 and strips optional ports`() {
        assertEquals("203.0.113.1", canonicalIpLiteral("203.0.113.1"))
        assertEquals("203.0.113.1", canonicalIpLiteral(" 203.0.113.1:1111 "))
        assertEquals("203.0.113.1", canonicalIpLiteral("\"203.0.113.1\""))
    }

    @Test
    fun `canonicalizes IPv6 representations and ports`() {
        assertEquals("0:0:0:0:0:0:0:1", canonicalIpLiteral("::1"))
        assertEquals("0:0:0:0:0:0:0:1", canonicalIpLiteral("[::1]:8080"))
        assertEquals("2001:db8:0:0:0:0:0:1", canonicalIpLiteral("2001:db8::1"))
        assertEquals("2001:db8:0:0:0:0:0:1", canonicalIpLiteral("2001:DB8:0:0:0:0:0:1"))
        assertEquals("fe80:0:0:0:0:0:0:1", canonicalIpLiteral("fe80::1%eth0"))
        assertEquals("203.0.113.1", canonicalIpLiteral("::ffff:203.0.113.1"))
    }

    @Test
    fun `rejects non-IP and malformed values`() {
        listOf(
            null,
            "",
            "   ",
            "unknown",
            "localhost",
            "proxy.internal",
            "203.0.113.1:0",
            "203.0.113.1:70000",
            "203.0.113.1:abc",
            "203.0.113.1:",
            "999.1.1.1",
            "1.2.3",
            "1.2.3.4.5",
            "010.0.0.1",
            "2001:db8:::1",
            "1.2.3.4/24",
            "a".repeat(300),
        ).forEach { value ->
            assertNull(canonicalIpLiteral(value), "Expected invalid value: $value")
        }
    }

    @Test
    fun `host addresses preserve non-IP peer names`() {
        assertEquals("localhost", canonicalHostAddress(" LOCALHOST "))
        assertEquals("2001:db8:0:0:0:0:0:1", canonicalHostAddress("2001:db8::1"))
        assertNull(canonicalHostAddress("  "))
    }
}
