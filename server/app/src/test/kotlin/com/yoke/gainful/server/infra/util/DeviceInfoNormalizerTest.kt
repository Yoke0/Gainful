package com.yoke.gainful.server.infra.util

import com.yoke.gainful.api.rest.DeviceInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.uuid.Uuid

class DeviceInfoNormalizerTest {
    @Test
    fun `normalizes structured device metadata`() {
        val installationId = Uuid.random()
        val normalized =
            DeviceInfoNormalizer.normalize(
                DeviceInfo(
                    installationId = " $installationId ",
                    platform = " Android ",
                    model = " Google \t Pixel   8 ",
                    osVersion = " 15 ",
                    appVersion = " 1.3.5 ",
                ),
            )

        assertEquals(
            DeviceInfo(
                installationId = installationId.toString(),
                platform = "android",
                model = "Google Pixel 8",
                osVersion = "15",
                appVersion = "1.3.5",
            ),
            normalized,
        )
    }

    @Test
    fun `invalid installation id is dropped without dropping other fields`() {
        val normalized =
            DeviceInfoNormalizer.normalize(
                DeviceInfo(
                    installationId = "not-a-uuid",
                    platform = "ios",
                    model = "iPhone",
                ),
            )

        assertEquals(
            DeviceInfo(
                installationId = null,
                platform = "ios",
                model = "iPhone",
            ),
            normalized,
        )
    }

    @Test
    fun `unknown platform maps to other`() {
        val normalized = DeviceInfoNormalizer.normalize(DeviceInfo(platform = "plan9"))

        assertEquals("other", normalized?.platform)
    }

    @Test
    fun `web platform is preserved`() {
        val normalized =
            DeviceInfoNormalizer.normalize(
                DeviceInfo(
                    platform = " WEB ",
                    model = "Chrome",
                    osVersion = "macOS",
                ),
            )

        assertEquals(
            DeviceInfo(
                platform = "web",
                model = "Chrome",
                osVersion = "macOS",
            ),
            normalized,
        )
    }

    @Test
    fun `blank and overlong fields are normalized`() {
        val normalized =
            DeviceInfoNormalizer.normalize(
                DeviceInfo(
                    platform = "  ",
                    model = " \u0000 ",
                    osVersion = "x".repeat(100),
                ),
            )

        assertEquals(DeviceInfo(osVersion = "x".repeat(32)), normalized)
    }

    @Test
    fun `all empty device metadata becomes null`() {
        assertNull(DeviceInfoNormalizer.normalize(DeviceInfo()))
        assertNull(DeviceInfoNormalizer.normalize(null))
    }

    @Test
    fun `legacy user agent is cleaned and truncated`() {
        assertEquals(500, DeviceInfoNormalizer.normalizeUserAgent("a".repeat(600))?.length)
        assertEquals("Test Device", DeviceInfoNormalizer.normalizeUserAgent(" Test\u0000 Device "))
        assertNull(DeviceInfoNormalizer.normalizeUserAgent("  "))
    }
}
