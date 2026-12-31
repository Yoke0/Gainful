package com.yoke.gainful.feature.account.security

import com.yoke.gainful.model.UserDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionPresentationTest {
    private val chromeOnMac =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    @Test
    fun `structured web session uses browser name and reported os version`() {
        val presentation =
            sessionDevicePresentation(
                device = UserDevice("web", "Chrome", "macOS 14", "1.4.2"),
                deviceInfo = chromeOnMac,
            )

        assertEquals("Chrome", presentation.title)
        assertEquals("web", presentation.platform)
        assertEquals("macOS 14", presentation.osVersion)
        assertTrue(presentation.isWebBrowser)
    }

    @Test
    fun `legacy session keeps the original user agent fallback`() {
        val presentation =
            sessionDevicePresentation(
                device = UserDevice("other", null, null, "1.4.2"),
                deviceInfo = chromeOnMac,
            )

        assertEquals(chromeOnMac, presentation.title)
        assertEquals("macos", presentation.platform)
        assertNull(presentation.osVersion)
        assertFalse(presentation.isWebBrowser)
    }

    @Test
    fun `legacy session without structured device metadata keeps the original fallback`() {
        val presentation =
            sessionDevicePresentation(
                device = null,
                deviceInfo = "Device (Mac OS X aarch64)",
            )

        assertEquals("Device (Mac OS X aarch64)", presentation.title)
        assertEquals("macos", presentation.platform)
        assertNull(presentation.osVersion)
        assertFalse(presentation.isWebBrowser)
    }

    @Test
    fun `stored model is used as-is without browser inference`() {
        val presentation =
            sessionDevicePresentation(
                device = UserDevice("web", chromeOnMac, null, "1.4.2"),
                deviceInfo = chromeOnMac,
            )

        assertEquals(chromeOnMac, presentation.title)
        assertEquals("web", presentation.platform)
    }

    @Test
    fun `legacy unknown session still uses the original user agent fallback`() {
        val presentation =
            sessionDevicePresentation(
                device = UserDevice("other", null, null, null),
                deviceInfo = "Device (Linux x86_64)",
            )

        assertEquals("Device (Linux x86_64)", presentation.title)
        assertEquals("linux", presentation.platform)
        assertNull(presentation.osVersion)
        assertFalse(presentation.isWebBrowser)
    }

    @Test
    fun `web session without a model uses the web browser fallback`() {
        val presentation =
            sessionDevicePresentation(
                device = UserDevice("web", null, null, "1.4.2"),
                deviceInfo = chromeOnMac,
            )

        assertNull(presentation.title)
        assertEquals("web", presentation.platform)
        assertTrue(presentation.isWebBrowser)
    }

    @Test
    fun `native device presentation is unchanged`() {
        val presentation =
            sessionDevicePresentation(
                device = UserDevice("macos", "MacBook Pro", "14.5", "1.4.2"),
                deviceInfo = "Desktop (Mac OS X aarch64)",
            )

        assertEquals("MacBook Pro", presentation.title)
        assertEquals("macos", presentation.platform)
        assertEquals("14.5", presentation.osVersion)
        assertFalse(presentation.isWebBrowser)
    }

    @Test
    fun `legacy native session can still infer its platform`() {
        val presentation =
            sessionDevicePresentation(
                device = UserDevice("other", null, null, "1.4.2"),
                deviceInfo = "Pixel 8 (Android 15)",
            )

        assertEquals("Pixel 8 (Android 15)", presentation.title)
        assertEquals("android", presentation.platform)
        assertNull(presentation.osVersion)
        assertFalse(presentation.isWebBrowser)
    }

    @Test
    fun `kiosk label is not mistaken for iOS`() {
        val presentation =
            sessionDevicePresentation(
                device = UserDevice("other", null, null, "1.4.2"),
                deviceInfo = "Kiosk (Linux)",
            )

        assertEquals("linux", presentation.platform)
    }
}
