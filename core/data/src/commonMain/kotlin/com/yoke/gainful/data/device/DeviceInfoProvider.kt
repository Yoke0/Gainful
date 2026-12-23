package com.yoke.gainful.data.device

import com.yoke.gainful.api.DeviceInfo

interface DeviceInfoProvider {
    suspend fun current(): DeviceInfo
}
