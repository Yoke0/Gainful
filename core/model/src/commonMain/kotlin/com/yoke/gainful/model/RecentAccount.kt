package com.yoke.gainful.model

/** A device-local recent login entry shown on the login screen. */
data class RecentAccount(
    val username: String,
    val avatarUrl: String? = null,
    val userId: String? = null,
)
