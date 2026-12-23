package com.yoke.gainful.network.device

import com.yoke.gainful.api.DeviceInfo
import com.yoke.gainful.common.BuildConfig

internal actual fun platformDeviceInfo(): DeviceInfo =
    DeviceInfo(
        platform = platformFromOsName(System.getProperty("os.name")),
        osVersion = System.getProperty("os.version")?.takeIf { it.isNotBlank() },
        appVersion = BuildConfig.APP_VERSION,
    )
