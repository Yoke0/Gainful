package com.yoke.gainful.api.rest

import kotlinx.serialization.Serializable

@Serializable
data class DeviceInfo(
    val installationId: String? = null,
    val platform: String? = null,
    val model: String? = null,
    val osVersion: String? = null,
    val appVersion: String? = null,
)
