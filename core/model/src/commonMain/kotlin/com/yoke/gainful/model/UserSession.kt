package com.yoke.gainful.model

data class UserSession(
    val id: String,
    val deviceInfo: String?,
    val device: UserDevice? = null,
    val ipAddress: String?,
    val createdAt: Long,
    val lastActiveAt: Long? = null,
    val isCurrent: Boolean,
)
