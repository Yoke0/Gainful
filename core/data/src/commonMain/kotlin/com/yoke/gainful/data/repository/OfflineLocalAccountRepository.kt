package com.yoke.gainful.data.repository

import com.yoke.gainful.datastore.LocalAccountsDataSource
import com.yoke.gainful.model.LocalAccount
import com.yoke.gainful.model.UserProfile
import kotlinx.coroutines.flow.Flow

class OfflineLocalAccountRepository(
    private val dataSource: LocalAccountsDataSource,
) : LocalAccountRepository {
    override val accounts: Flow<List<LocalAccount>> = dataSource.activeAccounts

    override val allAccounts: Flow<List<LocalAccount>> = dataSource.allAccounts

    override suspend fun get(accountId: String): LocalAccount? = dataSource.get(accountId)

    override suspend fun upsert(
        profile: UserProfile,
        now: Long,
        touchLastUsed: Boolean,
    ) {
        dataSource.upsertFromProfile(profile, now, touchLastUsed)
    }

    override suspend fun updateDisplay(profile: UserProfile) {
        dataSource.updateDisplay(profile)
    }

    override suspend fun touchLastUsed(
        accountId: String,
        now: Long,
    ) {
        dataSource.touchLastUsed(accountId, now)
    }

    override suspend fun markRemoving(
        accountId: String,
        now: Long,
    ) {
        dataSource.markRemoving(accountId, now)
    }

    override suspend fun remove(accountId: String) {
        dataSource.remove(accountId)
    }
}
