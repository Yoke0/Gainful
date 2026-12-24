package com.yoke.gainful.data.repository

import com.yoke.gainful.model.LocalAccount
import com.yoke.gainful.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface LocalAccountRepository {
    /** Active local accounts, most recently used first. */
    val accounts: Flow<List<LocalAccount>>

    /** Includes entries that are still being removed. */
    val allAccounts: Flow<List<LocalAccount>>

    suspend fun get(accountId: String): LocalAccount?

    suspend fun upsert(
        profile: UserProfile,
        now: Long,
        touchLastUsed: Boolean = true,
    )

    suspend fun updateDisplay(profile: UserProfile)

    suspend fun touchLastUsed(
        accountId: String,
        now: Long,
    )

    suspend fun markRemoving(
        accountId: String,
        now: Long,
    )

    suspend fun remove(accountId: String)
}
