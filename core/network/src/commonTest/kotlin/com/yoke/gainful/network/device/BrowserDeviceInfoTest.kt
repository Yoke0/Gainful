package com.yoke.gainful.network.device

import com.yoke.gainful.api.rest.DeviceInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BrowserDeviceInfoTest {
    private val chromeOnMac =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    @Test
    fun `builds structured web device info from user agent`() {
        val result =
            browserDeviceInfo(
                BrowserEnvironment(userAgent = chromeOnMac),
                appVersion = "1.4.2",
            )

        assertEquals(
            DeviceInfo(
                platform = "web",
                model = "Chrome",
                osVersion = "macOS",
                appVersion = "1.4.2",
            ),
            result,
        )
    }

    @Test
    fun `prefers specific browser brands over the generic chromium brand`() {
        val chrome =
            browserDeviceInfo(
                BrowserEnvironment(
                    userAgent = "Mozilla/5.0",
                    brands = listOf("Not_A Brand", "Chromium", "Google Chrome"),
                ),
                appVersion = "1.4.2",
            )
        val edge =
            browserDeviceInfo(
                BrowserEnvironment(
                    userAgent = "Mozilla/5.0",
                    brands = listOf("Chromium", "Microsoft Edge"),
                ),
                appVersion = "1.4.2",
            )

        assertEquals("Chrome", chrome.model)
        assertEquals("Edge", edge.model)
    }

    @Test
    fun `uses user agent fallback when brand hints are unavailable`() {
        val safari =
            browserDeviceInfo(
                BrowserEnvironment(
                    userAgent =
                        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 " +
                            "(KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1",
                ),
                appVersion = "1.4.2",
            )
        val android =
            browserDeviceInfo(
                BrowserEnvironment(
                    userAgent =
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
                ),
                appVersion = "1.4.2",
            )

        assertEquals("Safari", safari.model)
        assertEquals("iOS 18.1", safari.osVersion)
        assertEquals("Chrome", android.model)
        assertEquals("Android 14", android.osVersion)
    }

    @Test
    fun `uses platform hints when the user agent is reduced`() {
        val result =
            browserDeviceInfo(
                BrowserEnvironment(
                    userAgent = "Mozilla/5.0",
                    brands = listOf("Chromium"),
                    platformHint = "Chrome OS",
                ),
                appVersion = "1.4.2",
            )

        assertEquals("Chromium", result.model)
        assertEquals("ChromeOS", result.osVersion)
    }

    @Test
    fun `unknown browser user agent keeps a web platform and omits the model`() {
        val result =
            browserDeviceInfo(
                BrowserEnvironment(userAgent = "Mozilla/5.0 (X11; Linux x86_64) Gecko/20100101"),
                appVersion = " 1.4.2 ",
            )

        assertEquals("web", result.platform)
        assertNull(result.model)
        assertEquals("Linux", result.osVersion)
        assertEquals("1.4.2", result.appVersion)
    }

    @Test
    fun `caps reported fields to server limits`() {
        val result =
            browserDeviceInfo(
                BrowserEnvironment(userAgent = chromeOnMac),
                appVersion = "v".repeat(80),
            )

        assertEquals(32, result.appVersion?.length)
    }
}
