package com.yoke.gainful.network.device

import com.yoke.gainful.api.rest.BrowserUserAgent
import com.yoke.gainful.api.rest.DeviceInfo

internal data class BrowserEnvironment(
    val userAgent: String,
    val brands: List<String> = emptyList(),
    val platformHint: String? = null,
)

internal fun browserDeviceInfo(
    environment: BrowserEnvironment,
    appVersion: String,
): DeviceInfo =
    DeviceInfo(
        platform = "web",
        model = browserName(environment.brands, environment.userAgent)?.take(MAX_MODEL_LENGTH),
        osVersion =
            browserOsLabel(environment.userAgent, environment.platformHint)
                ?.take(MAX_OS_VERSION_LENGTH),
        appVersion = appVersion.trim().takeIf { it.isNotEmpty() }?.take(MAX_APP_VERSION_LENGTH),
    )

private const val MAX_MODEL_LENGTH = 64
private const val MAX_OS_VERSION_LENGTH = 32
private const val MAX_APP_VERSION_LENGTH = 32

private fun browserName(
    brands: List<String>,
    userAgent: String,
): String? {
    val brandName = brands.firstNotNullOfOrNull(::friendlyBrowserName)
    if (brandName != null) return brandName
    return BrowserUserAgent.browserName(userAgent)
        ?: brands.firstOrNull { it.equals("Chromium", ignoreCase = true) }?.let { "Chromium" }
}

private fun friendlyBrowserName(brand: String): String? {
    val value = brand.trim()
    if (value.isEmpty() || (value.contains("Not", ignoreCase = true) && value.contains("Brand", ignoreCase = true))) {
        return null
    }
    return when {
        value.equals("Microsoft Edge", ignoreCase = true) -> "Edge"
        value.equals("Google Chrome", ignoreCase = true) -> "Chrome"
        value.equals("Brave", ignoreCase = true) -> "Brave"
        value.equals("Opera", ignoreCase = true) -> "Opera"
        value.equals("Samsung Internet", ignoreCase = true) -> "Samsung Internet"
        value.equals("Firefox", ignoreCase = true) -> "Firefox"
        value.equals("Safari", ignoreCase = true) -> "Safari"
        else -> null
    }
}

private fun browserOsLabel(
    userAgent: String,
    platformHint: String?,
): String? =
    BrowserUserAgent.osLabel(userAgent)
        ?: when (platformHint?.trim()?.lowercase()) {
            "android" -> "Android"
            "ios" -> "iOS"
            "macos" -> "macOS"
            "windows" -> "Windows"
            "linux" -> "Linux"
            "chrome os", "chromeos" -> "ChromeOS"
            else -> null
        }
