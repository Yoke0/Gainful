package com.yoke.gainful.data.device

import com.yoke.gainful.api.rest.DeviceInfo

interface DeviceInfoProvider {
    suspend fun current(): DeviceInfo
}
