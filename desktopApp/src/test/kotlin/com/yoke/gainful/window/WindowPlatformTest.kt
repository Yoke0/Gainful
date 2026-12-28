package com.yoke.gainful.window

import com.yoke.gainful.common.DesktopOs
import kotlin.test.Test
import kotlin.test.assertSame

class WindowPlatformTest {
    @Test
    fun mapsDesktopOsToWindowPlatform() {
        assertSame(MacOsPlatform, detectWindowPlatform(DesktopOs.MACOS))
        assertSame(WindowsPlatform, detectWindowPlatform(DesktopOs.WINDOWS))
        assertSame(LinuxPlatform, detectWindowPlatform(DesktopOs.LINUX))
        assertSame(OtherPlatform, detectWindowPlatform(DesktopOs.OTHER))
    }
}
