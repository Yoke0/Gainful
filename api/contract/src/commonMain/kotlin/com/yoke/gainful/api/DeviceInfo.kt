package com.yoke.gainful.api

import kotlinx.serialization.Serializable

@Serializable
data class DeviceInfo(
    val installationId: String? = null,
    val platform: String? = null,
    val model: String? = null,
    val osVersion: String? = null,
    val appVersion: String? = null,
)
