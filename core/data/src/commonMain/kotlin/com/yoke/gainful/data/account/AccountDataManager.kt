package com.yoke.gainful.data.account

import com.yoke.gainful.database.dao.PnlCacheDao
import com.yoke.gainful.database.dao.SyncQueueDao
import com.yoke.gainful.database.dao.TransactionDao
import com.yoke.gainful.datastore.AccountDataStore
import com.yoke.gainful.datastore.AccountImportDataSource
import com.yoke.gainful.datastore.AccountSyncDataSource
import com.yoke.gainful.datastore.AccountWatchlistDataSource
import kotlinx.coroutines.flow.first

/**
 * Account-scoped snapshot/cleaner used by the removal flow. It never touches the device-level
 * account registry, active session marker or recent login history.
 */
class AccountDataManager(
    private val accountId: String,
    private val accountDataStore: AccountDataStore,
    private val transactionDao: TransactionDao,
    private val syncQueueDao: SyncQueueDao,
    private val pnlCacheDao: PnlCacheDao,
    private val watchlistDataSource: AccountWatchlistDataSource,
    private val importDataSource: AccountImportDataSource,
    private val syncDataSource: AccountSyncDataSource,
    private val migrationDataHandler: MigrationDataHandler,
) : AccountDataChecker, AccountDataCleaner {
    override suspend fun snapshot(): AccountDataSnapshot {
        val watchlistState = watchlistDataSource.readSyncState()
        return AccountDataSnapshot(
            hasTransactions = transactionDao.hasAny(accountId),
            pendingSyncCount = syncQueueDao.count(accountId),
            hasWatchlist =
                watchlistState.localQuoteIds.isNotEmpty() ||
                    watchlistState.baseQuoteIds.isNotEmpty(),
            hasPnlCache = pnlCacheDao.hasAny(accountId),
            hasImportSummary = importDataSource.lastImport.first().at > 0,
            hasSyncCursor =
                syncDataSource.getTransactionCursor() != null ||
                    syncDataSource.getLegacyLastTransactionSyncTime() > 0,
            hasMigrationData = migrationDataHandler.hasMigrationData(),
            hasPendingWatchlistChanges = watchlistState.hasPendingChanges,
        )
    }

    override suspend fun clearAccountData() {
        // Clear account-owned state before removing the account map entry so an interrupted
        // cleanup never leaves a recreated empty entry that looks like a live account.
        syncDataSource.clearSyncState()
        migrationDataHandler.clearMigrationData()
        syncQueueDao.deleteAll(accountId)
        transactionDao.deleteAll(accountId)
        pnlCacheDao.deleteAll(accountId)
        watchlistDataSource.clear()
        importDataSource.clear()
        accountDataStore.remove()
    }
}
