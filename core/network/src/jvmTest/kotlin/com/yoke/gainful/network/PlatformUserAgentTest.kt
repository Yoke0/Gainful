package com.yoke.gainful.network

import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformUserAgentTest {
    @Test
    fun `uses trimmed account name`() {
        assertEquals(
            "bytedance (Mac OS X aarch64)",
            desktopUserAgent(" bytedance ", "Mac OS X", "aarch64"),
        )
    }

    @Test
    fun `falls back to desktop when account name is unusable`() {
        val expected = "Desktop (Mac OS X aarch64)"

        assertEquals(expected, desktopUserAgent(null, "Mac OS X", "aarch64"))
        assertEquals(expected, desktopUserAgent("   ", "Mac OS X", "aarch64"))
        assertEquals(expected, desktopUserAgent("张三", "Mac OS X", "aarch64"))
        assertEquals(expected, desktopUserAgent("line\nbreak", "Mac OS X", "aarch64"))
    }
}
