package com.yoke.gainful.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopOsTest {
    @Test
    fun mapsKnownOperatingSystemNames() {
        assertEquals(DesktopOs.MACOS, DesktopOs.fromOsName("Mac OS X"))
        assertEquals(DesktopOs.MACOS, DesktopOs.fromOsName("Darwin"))
        assertEquals(DesktopOs.WINDOWS, DesktopOs.fromOsName("Windows 11"))
        assertEquals(DesktopOs.LINUX, DesktopOs.fromOsName("Linux"))
        assertEquals(DesktopOs.OTHER, DesktopOs.fromOsName("FreeBSD"))
        assertEquals(DesktopOs.OTHER, DesktopOs.fromOsName(null))
        assertEquals(DesktopOs.OTHER, DesktopOs.fromOsName(""))
    }

    @Test
    fun exposesPlatformFlags() {
        assertTrue(DesktopOs.MACOS.isMacOs)
        assertFalse(DesktopOs.MACOS.isWindows)
        assertTrue(DesktopOs.WINDOWS.isWindows)
        assertTrue(DesktopOs.LINUX.isLinux)
        assertFalse(DesktopOs.OTHER.isLinux)
    }
}
