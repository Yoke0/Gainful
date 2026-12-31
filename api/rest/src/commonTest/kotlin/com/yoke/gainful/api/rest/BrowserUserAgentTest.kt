package com.yoke.gainful.api.rest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BrowserUserAgentTest {
    private val chromeOnMac =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private val safariOnIos =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"
    private val edgeOnWindows =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0"
    private val firefoxOnLinux =
        "Mozilla/5.0 (X11; Linux x86_64; rv:133.0) Gecko/20100101 Firefox/133.0"
    private val chromeOnAndroid =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    @Test
    fun `detects common browser names`() {
        assertEquals("Chrome", BrowserUserAgent.browserName(chromeOnMac))
        assertEquals("Safari", BrowserUserAgent.browserName(safariOnIos))
        assertEquals("Edge", BrowserUserAgent.browserName(edgeOnWindows))
        assertEquals("Firefox", BrowserUserAgent.browserName(firefoxOnLinux))
        assertEquals("Chrome", BrowserUserAgent.browserName(chromeOnAndroid))
    }

    @Test
    fun `extracts operating system labels from browser and app user agents`() {
        assertEquals("macOS", BrowserUserAgent.osLabel(chromeOnMac))
        assertEquals("iOS 18.1", BrowserUserAgent.osLabel(safariOnIos))
        assertEquals("Windows", BrowserUserAgent.osLabel(edgeOnWindows))
        assertEquals("Linux", BrowserUserAgent.osLabel(firefoxOnLinux))
        assertEquals("Android 14", BrowserUserAgent.osLabel(chromeOnAndroid))
        assertEquals("Android 15", BrowserUserAgent.osLabel("Pixel 8 (Android 15)"))
        assertEquals("iOS 18.1", BrowserUserAgent.osLabel("iPhone (iOS 18.1)"))
        assertEquals("macOS", BrowserUserAgent.osLabel("Desktop (Mac OS X aarch64)"))
        assertEquals("Linux", BrowserUserAgent.osLabel("Kiosk (Linux)"))
        assertNull(BrowserUserAgent.osLabel("Unknown device"))
    }
}
