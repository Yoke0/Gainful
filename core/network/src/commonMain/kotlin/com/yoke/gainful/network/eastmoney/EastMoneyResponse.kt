package com.yoke.gainful.network.eastmoney

import kotlinx.serialization.Serializable

@Serializable
data class EastMoneyResponse<T>(
    val rc: Int = 0,
    val data: T? = null,
)
