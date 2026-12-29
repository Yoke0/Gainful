package com.yoke.gainful.model

data class AvatarHistory(
    val currentAvatarUrl: String?,
    val items: List<AvatarHistoryEntry>,
)

data class AvatarHistoryEntry(
    val fileId: String,
    val avatarUrl: String,
    val lastUsedAt: Long,
    val isCurrent: Boolean,
)
