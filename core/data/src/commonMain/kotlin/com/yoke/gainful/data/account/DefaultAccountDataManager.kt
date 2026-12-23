package com.yoke.gainful.data.account

import com.yoke.gainful.database.dao.PnlCacheDao
import com.yoke.gainful.database.dao.SyncQueueDao
import com.yoke.gainful.database.dao.TransactionDao
import com.yoke.gainful.datastore.AccountStateDataSource
import com.yoke.gainful.datastore.ImportDataSource
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.datastore.WatchlistDataSource
import kotlinx.coroutines.flow.first

/**
 * Single source of truth for detecting and clearing locally owned account data.
 *
 * Only user-confirmed cleanup paths may call [clearAccountData]; device data such as app
 * settings, assets, quote snapshots, and K-line caches is intentionally left untouched.
 */
internal class DefaultAccountDataManager(
    private val transactionDao: TransactionDao,
    private val syncQueueDao: SyncQueueDao,
    private val pnlCacheDao: PnlCacheDao,
    private val watchlistDataSource: WatchlistDataSource,
    private val importDataSource: ImportDataSource,
    private val syncDataSource: SyncDataSource,
    private val accountStateDataSource: AccountStateDataSource,
    private val migrationDataHandler: MigrationDataHandler,
) : AccountDataChecker, AccountDataCleaner {
    override suspend fun snapshot(): AccountDataSnapshot =
        AccountDataSnapshot(
            hasTransactions = transactionDao.hasAny(),
            pendingSyncCount = syncQueueDao.count(),
            hasWatchlist = watchlistDataSource.quoteIds.first().isNotEmpty(),
            hasPnlCache = pnlCacheDao.hasAny(),
            hasImportSummary = importDataSource.lastImport.first().at > 0,
            hasSyncCursor = syncDataSource.lastTransactionSyncTime.first() > 0,
            hasMigrationData = migrationDataHandler.hasMigrationData(),
        )

    override suspend fun clearAccountData() {
        // Clear ownership and the sync cursor first: if a later delete fails, the remaining rows
        // are treated as unowned and a full sync can still rebuild them instead of resuming from
        // a stale cursor under the next account.
        accountStateDataSource.clearLastUserId()
        syncDataSource.clearSyncState()
        syncQueueDao.deleteAll()
        transactionDao.deleteAll()
        pnlCacheDao.deleteAll()
        watchlistDataSource.clear()
        importDataSource.clear()
        migrationDataHandler.clearMigrationData()
    }
}
