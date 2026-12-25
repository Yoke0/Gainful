package com.yoke.gainful.model

data class UserProfile(
    val id: String,
    val username: String,
    val email: String,
    val nickname: String? = null,
    val avatarUrl: String? = null,
    val createdAt: Long = 0L,
    val emailVerifiedAt: Long? = null,
    val passwordUpdatedAt: Long? = null,
    val passwordStrength: String? = null,
)
