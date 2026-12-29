package com.yoke.gainful.api.rest

import kotlinx.serialization.Serializable

@Serializable
data class AvatarHistoryItem(
    val fileId: String,
    val avatarUrl: String,
    val createdAt: Long,
    val lastUsedAt: Long = 0L,
    val isCurrent: Boolean,
)

@Serializable
data class AvatarHistoryResponse(
    val currentAvatarUrl: String? = null,
    val items: List<AvatarHistoryItem>,
)
