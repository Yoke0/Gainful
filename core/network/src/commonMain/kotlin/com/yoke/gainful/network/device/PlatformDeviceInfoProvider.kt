package com.yoke.gainful.network.device

import com.yoke.gainful.api.DeviceInfo

interface PlatformDeviceInfoProvider {
    fun current(): DeviceInfo
}

internal expect fun platformDeviceInfo(): DeviceInfo

internal class PlatformDeviceInfoProviderImpl : PlatformDeviceInfoProvider {
    override fun current(): DeviceInfo = platformDeviceInfo()
}

internal fun platformFromOsName(osName: String?): String {
    val value = osName.orEmpty()
    return when {
        value.contains("mac", ignoreCase = true) -> "macos"
        value.contains("win", ignoreCase = true) -> "windows"
        value.contains("linux", ignoreCase = true) -> "linux"
        else -> "other"
    }
}
