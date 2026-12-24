package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.model.LocalAccount
import com.yoke.gainful.model.LocalAccountState
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.LocalAccountProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class LocalAccountsDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    val activeAccounts: Flow<List<LocalAccount>> =
        dataStore.data.map { data ->
            data.local_accounts
                .map { (id, account) -> account.toLocalAccount(id) }
                .filter { it.state == LocalAccountState.ACTIVE }
                .sortedWith(compareByDescending<LocalAccount> { it.lastUsedAt }.thenBy { it.createdAt })
        }

    val allAccounts: Flow<List<LocalAccount>> =
        dataStore.data.map { data ->
            data.local_accounts
                .map { (id, account) -> account.toLocalAccount(id) }
                .sortedWith(compareByDescending<LocalAccount> { it.lastUsedAt }.thenBy { it.createdAt })
        }

    suspend fun get(accountId: String): LocalAccount? = allAccounts.first().firstOrNull { it.id == accountId }

    suspend fun getActive(accountId: String): LocalAccount? =
        activeAccounts.first().firstOrNull { it.id == accountId }

    /**
     * Creates or refreshes a registry entry from an authenticated profile. A removing account is
     * never resurrected by a late profile refresh.
     */
    suspend fun upsertFromProfile(
        profile: UserProfile,
        now: Long,
        touchLastUsed: Boolean = true,
    ) {
        dataStore.updateData { data ->
            val existing = data.local_accounts[profile.id]
            val state = existing?.state ?: LocalAccountState.ACTIVE.ordinal
            val createdAt = existing?.created_at?.takeIf { it > 0L } ?: now
            val lastUsedAt =
                if (touchLastUsed) {
                    now
                } else {
                    existing?.last_used_at?.takeIf { it > 0L } ?: createdAt
                }
            data.copy(
                local_accounts =
                    data.local_accounts +
                        (
                            profile.id to
                                LocalAccountProto(
                                    username = profile.username,
                                    nickname = profile.nickname.orEmpty(),
                                    avatar_url = profile.avatarUrl.orEmpty(),
                                    created_at = createdAt,
                                    last_used_at = lastUsedAt,
                                    state = state,
                                    removal_started_at = existing?.removal_started_at ?: 0L,
                                )
                        ),
            )
        }
    }

    /** Updates display metadata without changing createdAt, lastUsedAt or removal state. */
    suspend fun updateDisplay(profile: UserProfile) {
        dataStore.updateData { data ->
            val existing = data.local_accounts[profile.id] ?: return@updateData data
            data.copy(
                local_accounts =
                    data.local_accounts +
                        (
                            profile.id to
                                existing.copy(
                                    username = profile.username,
                                    nickname = profile.nickname.orEmpty(),
                                    avatar_url = profile.avatarUrl.orEmpty(),
                                )
                        ),
            )
        }
    }

    suspend fun touchLastUsed(
        accountId: String,
        now: Long,
    ) {
        dataStore.updateData { data ->
            val existing = data.local_accounts[accountId] ?: return@updateData data
            data.copy(
                local_accounts =
                    data.local_accounts +
                        (accountId to existing.copy(last_used_at = now)),
            )
        }
    }

    suspend fun markRemoving(
        accountId: String,
        now: Long,
    ) {
        dataStore.updateData { data ->
            val existing = data.local_accounts[accountId] ?: return@updateData data
            data.copy(
                local_accounts =
                    data.local_accounts +
                        (
                            accountId to
                                existing.copy(
                                    state = LocalAccountState.REMOVING.ordinal,
                                    removal_started_at = now,
                                )
                        ),
            )
        }
    }

    suspend fun remove(accountId: String) {
        dataStore.updateData { data ->
            data.copy(local_accounts = data.local_accounts - accountId)
        }
    }

    private fun LocalAccountProto.toLocalAccount(id: String): LocalAccount =
        LocalAccount(
            id = id,
            username = username,
            nickname = nickname.ifEmpty { null },
            avatarUrl = avatar_url.ifEmpty { null },
            createdAt = created_at,
            lastUsedAt = last_used_at,
            state =
                LocalAccountState.entries.getOrElse(state) {
                    LocalAccountState.ACTIVE
                },
            removalStartedAt = removal_started_at.takeIf { it > 0L },
        )
}
