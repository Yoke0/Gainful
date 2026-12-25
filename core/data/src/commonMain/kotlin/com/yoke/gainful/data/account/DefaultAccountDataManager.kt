package com.yoke.gainful.data.account

import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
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
    private val accountId: String = LEGACY_ACCOUNT_ID,
) : AccountDataChecker, AccountDataCleaner {
    override suspend fun snapshot(): AccountDataSnapshot =
        AccountDataSnapshot(
            hasTransactions = transactionDao.hasAny(accountId),
            pendingSyncCount = syncQueueDao.count(accountId),
            hasWatchlist = watchlistDataSource.quoteIds.first().isNotEmpty(),
            hasPnlCache = pnlCacheDao.hasAny(accountId),
            hasImportSummary = importDataSource.lastImport.first().at > 0,
            // A cursor or legacy boundary marks resumable account data. lastSyncAt is only used
            // for foreground freshness checks and must not make an empty synced account look like
            // it owns local data.
            hasSyncCursor =
                syncDataSource.getTransactionCursor() != null ||
                    syncDataSource.getLegacyLastTransactionSyncTime() > 0,
            hasMigrationData = migrationDataHandler.hasMigrationData(),
        )

    override suspend fun clearAccountData() {
        // Clear ownership, sync state, and the migration backup first: if a later delete fails,
        // the remaining rows are treated as unowned and a full sync can still rebuild them, and
        // an interrupted cleanup cannot leave an old migration backup that would be restored.
        accountStateDataSource.clearLastUserId()
        syncDataSource.clearSyncState()
        migrationDataHandler.clearMigrationData()
        syncQueueDao.deleteAll(accountId)
        transactionDao.deleteAll(accountId)
        pnlCacheDao.deleteAll(accountId)
        watchlistDataSource.clear()
        importDataSource.clear()
    }
}
