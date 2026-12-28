package com.yoke.gainful.window

import com.yoke.gainful.common.DesktopOs
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class WindowPlatformTest {
    @Test
    fun mapsDesktopOsToWindowPlatform() {
        assertSame(MacOsPlatform, detectWindowPlatform(DesktopOs.MACOS))
        assertSame(WindowsPlatform, detectWindowPlatform(DesktopOs.WINDOWS))
        assertSame(LinuxPlatform, detectWindowPlatform(DesktopOs.LINUX))
        assertSame(OtherPlatform, detectWindowPlatform(DesktopOs.OTHER))
    }

    @Test
    fun mapsNativeWindowDecorationSetting() {
        assertFalse(MacOsPlatform.undecorated)
        assertTrue(LinuxPlatform.undecorated)
        assertFalse(OtherPlatform.undecorated)
    }
}
