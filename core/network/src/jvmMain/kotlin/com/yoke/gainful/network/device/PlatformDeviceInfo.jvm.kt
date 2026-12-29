package com.yoke.gainful.network.device

import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.common.BuildConfig
import com.yoke.gainful.common.DesktopOs

internal actual fun platformDeviceInfo(): DeviceInfo =
    DeviceInfo(
        platform = DesktopOs.current().devicePlatformName(),
        osVersion = System.getProperty("os.version")?.takeIf { it.isNotBlank() },
        appVersion = BuildConfig.APP_VERSION,
    )

internal fun DesktopOs.devicePlatformName(): String =
    when (this) {
        DesktopOs.MACOS -> "macos"
        DesktopOs.WINDOWS -> "windows"
        DesktopOs.LINUX -> "linux"
        DesktopOs.OTHER -> "other"
    }
