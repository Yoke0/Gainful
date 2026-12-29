package com.yoke.gainful.api.rest

import kotlinx.serialization.Serializable

@Serializable
data class AvatarResponse(
    val avatarUrl: String,
)
