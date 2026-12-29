package com.yoke.gainful.network.device

import android.os.Build
import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.common.BuildConfig

internal actual fun platformDeviceInfo(): DeviceInfo {
    val manufacturer = Build.MANUFACTURER.trim()
    val model = Build.MODEL.trim()
    val displayModel =
        when {
            manufacturer.isEmpty() -> model
            model.isEmpty() -> manufacturer
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }.takeIf { it.isNotEmpty() }

    return DeviceInfo(
        platform = "android",
        model = displayModel,
        osVersion = Build.VERSION.RELEASE.takeIf { it.isNotBlank() },
        appVersion = BuildConfig.APP_VERSION,
    )
}
