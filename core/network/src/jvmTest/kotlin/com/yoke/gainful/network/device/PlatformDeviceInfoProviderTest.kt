package com.yoke.gainful.network.device

import com.yoke.gainful.common.DesktopOs
import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformDeviceInfoProviderTest {
    @Test
    fun `maps desktop operating systems`() {
        assertEquals("macos", DesktopOs.fromOsName("Mac OS X").devicePlatformName())
        assertEquals("windows", DesktopOs.fromOsName("Windows 11").devicePlatformName())
        assertEquals("linux", DesktopOs.fromOsName("Linux").devicePlatformName())
        assertEquals("other", DesktopOs.fromOsName("Unknown OS").devicePlatformName())
        assertEquals("other", DesktopOs.fromOsName(null).devicePlatformName())
    }
}
