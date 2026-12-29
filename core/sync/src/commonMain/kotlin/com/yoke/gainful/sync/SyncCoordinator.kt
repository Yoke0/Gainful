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
    private val scheduler: SyncScheduler,
    private val pushSync: SyncPushService,
) : SyncLifecycle {
    override fun startPeriodicSync() {
        scheduler.start()
        pushSync.onForeground()
    }

    override fun stopPeriodicSync() {
        scheduler.stop()
        pushSync.stop()
        transactionSync.stopPeriodicSync()
        watchlistSync.stopPeriodicSync()
    }

    fun pausePeriodicSync() {
        scheduler.pause()
        pushSync.stop()
        transactionSync.pausePeriodicSync()
        watchlistSync.pausePeriodicSync()
    }

    override suspend fun stopAndAwait() {
        coroutineScope {
            launch { scheduler.stopAndAwait() }
            launch { pushSync.stopAndAwait() }
            launch { transactionSync.stopAndAwait() }
            launch { watchlistSync.stopAndAwait() }
        }
    }

    fun retrySync() {
        scheduler.retryAll()
        pushSync.retry()
    }

    fun requestTransactionSyncIfStale() {
        scheduler.requestTransactionsIfStale()
    }

    val syncErrors = merge(transactionSync.syncErrors, watchlistSync.syncErrors)
}
