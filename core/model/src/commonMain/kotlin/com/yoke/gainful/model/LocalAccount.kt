package com.yoke.gainful.model

enum class LocalAccountState {
    ACTIVE,
    REMOVING,
}

/**
 * Device-local account registry entry. It is display metadata only: credentials, tokens and
 * email are never stored here.
 */
data class LocalAccount(
    val id: String,
    val username: String,
    val nickname: String? = null,
    val avatarUrl: String? = null,
    val createdAt: Long = 0L,
    val lastUsedAt: Long = 0L,
    val state: LocalAccountState = LocalAccountState.ACTIVE,
    val removalStartedAt: Long? = null,
)
