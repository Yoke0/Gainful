package com.yoke.gainful.network.device

import com.yoke.gainful.api.rest.DeviceInfo

interface PlatformDeviceInfoProvider {
    fun current(): DeviceInfo
}

internal expect fun platformDeviceInfo(): DeviceInfo

internal class PlatformDeviceInfoProviderImpl : PlatformDeviceInfoProvider {
    override fun current(): DeviceInfo = platformDeviceInfo()
}
