package com.yoke.gainful.data.repository

import com.yoke.gainful.datastore.AccountWatchlistDataSource
import com.yoke.gainful.model.WatchlistEntry
import com.yoke.gainful.model.WatchlistSyncState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface WatchlistSyncScope {
    val accountId: String
    val watchlistSync: WatchlistSyncStore
}

interface WatchlistSyncScopeProvider {
    val current: StateFlow<WatchlistSyncScope?>
}

interface WatchlistSyncStore {
    val state: Flow<WatchlistSyncState>

    suspend fun readSyncState(): WatchlistSyncState

    suspend fun applyServerSnapshot(
        serverItems: List<WatchlistEntry>,
        serverVersion: Long,
        syncedAt: Long,
    )

    suspend fun setLastSyncedAt(time: Long)

    suspend fun clearSyncState()
}

internal class AccountWatchlistSyncStore(
    private val dataSource: AccountWatchlistDataSource,
) : WatchlistSyncStore {
    override val state: Flow<WatchlistSyncState> = dataSource.syncState

    override suspend fun readSyncState(): WatchlistSyncState = dataSource.readSyncState()

    override suspend fun applyServerSnapshot(
        serverItems: List<WatchlistEntry>,
        serverVersion: Long,
        syncedAt: Long,
    ) = dataSource.applyServerSnapshot(serverItems, serverVersion, syncedAt)

    override suspend fun setLastSyncedAt(time: Long) = dataSource.setLastSyncedAt(time)

    override suspend fun clearSyncState() = dataSource.clearSyncState()
}
