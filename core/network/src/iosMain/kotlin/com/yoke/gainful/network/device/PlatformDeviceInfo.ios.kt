package com.yoke.gainful.network.device

import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.common.BuildConfig
import platform.UIKit.UIDevice

internal actual fun platformDeviceInfo(): DeviceInfo {
    val device = UIDevice.currentDevice
    return DeviceInfo(
        platform = "ios",
        model = device.model.takeIf { it.isNotBlank() },
        osVersion = device.systemVersion.takeIf { it.isNotBlank() },
        appVersion = BuildConfig.APP_VERSION,
    )
}
