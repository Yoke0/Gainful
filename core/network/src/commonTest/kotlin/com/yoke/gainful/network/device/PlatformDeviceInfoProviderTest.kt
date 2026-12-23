package com.yoke.gainful.network.device

import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformDeviceInfoProviderTest {
    @Test
    fun `maps desktop operating system names`() {
        assertEquals("macos", platformFromOsName("Mac OS X"))
        assertEquals("windows", platformFromOsName("Windows 11"))
        assertEquals("linux", platformFromOsName("Linux"))
        assertEquals("other", platformFromOsName("Unknown OS"))
        assertEquals("other", platformFromOsName(null))
    }
}
