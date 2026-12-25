package com.yoke.gainful.sync

import com.yoke.gainful.data.repository.SyncLifecycle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * Starts/stops every account-scoped sync service as one lifecycle. Transaction sync remains
 * responsible for its migration/cursor prompts; watchlist sync has no blocking prompts.
 */
class SyncCoordinator(
    private val transactionSync: TransactionSyncService,
    private val watchlistSync: WatchlistSyncService,
) : SyncLifecycle {
    override fun startPeriodicSync() {
        transactionSync.startPeriodicSync()
        watchlistSync.startPeriodicSync()
    }

    override fun stopPeriodicSync() {
        transactionSync.stopPeriodicSync()
        watchlistSync.stopPeriodicSync()
    }

    override suspend fun stopAndAwait() {
        coroutineScope {
            launch { transactionSync.stopAndAwait() }
            launch { watchlistSync.stopAndAwait() }
        }
    }

    fun retrySync() {
        transactionSync.retrySync()
        watchlistSync.retrySync()
    }

    val syncErrors = merge(transactionSync.syncErrors, watchlistSync.syncErrors)
}
