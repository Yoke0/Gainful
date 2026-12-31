package com.yoke.gainful.feature.account.security

import com.yoke.gainful.model.UserDevice

internal data class SessionDevicePresentation(
    val title: String?,
    val platform: String?,
    val osVersion: String?,
    val isWebBrowser: Boolean,
)

internal fun sessionDevicePresentation(
    device: UserDevice?,
    deviceInfo: String?,
): SessionDevicePresentation {
    val storedPlatform =
        device
            ?.platform
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.isNotEmpty() && it != "other" }
    val platform =
        when {
            storedPlatform != null -> storedPlatform
            else -> platformFromDeviceInfo(deviceInfo)
        }
    val isWebBrowser = platform == "web"
    val storedModel = device?.model?.trim()?.takeIf { it.isNotEmpty() }
    val title =
        storedModel
            ?: if (isWebBrowser) null else deviceInfo?.trim()?.takeIf { it.isNotEmpty() }
    val osVersion = device?.osVersion?.trim()?.takeIf { it.isNotEmpty() }

    return SessionDevicePresentation(
        title = title,
        platform = platform,
        osVersion = osVersion,
        isWebBrowser = isWebBrowser,
    )
}

private fun platformFromDeviceInfo(deviceInfo: String?): String? {
    val value = deviceInfo.orEmpty()
    return when {
        value.contains("android", ignoreCase = true) -> "android"
        value.contains("ipad", ignoreCase = true) -> "ipados"
        value.contains("iphone", ignoreCase = true) || iosToken.containsMatchIn(value) -> "ios"
        value.contains("mac", ignoreCase = true) -> "macos"
        value.contains("windows", ignoreCase = true) -> "windows"
        value.contains("linux", ignoreCase = true) -> "linux"
        else -> null
    }
}

private val iosToken = Regex("\\biOS\\b", RegexOption.IGNORE_CASE)
