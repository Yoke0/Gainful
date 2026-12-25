package com.yoke.gainful.data.account

import com.yoke.gainful.data.repository.AccountSettingsRepository
import com.yoke.gainful.data.repository.AccountWatchlistSyncStore
import com.yoke.gainful.data.repository.ImportRepository
import com.yoke.gainful.data.repository.OfflineAccountImportRepository
import com.yoke.gainful.data.repository.OfflineAccountSettingsRepository
import com.yoke.gainful.data.repository.OfflineAccountWatchlistRepository
import com.yoke.gainful.data.repository.OfflinePnlCacheRepository
import com.yoke.gainful.data.repository.OfflineSyncQueueRepository
import com.yoke.gainful.data.repository.OfflineTransactionRepository
import com.yoke.gainful.data.repository.PnlCacheRepository
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.WatchlistRepository
import com.yoke.gainful.data.repository.WatchlistSyncScope
import com.yoke.gainful.data.repository.WatchlistSyncStore
import com.yoke.gainful.database.dao.PnlCacheDao
import com.yoke.gainful.database.dao.SyncQueueDao
import com.yoke.gainful.database.dao.TransactionDao
import com.yoke.gainful.database.dao.TransactionMigrationDao
import com.yoke.gainful.datastore.AccountDataStore
import com.yoke.gainful.datastore.AccountDataStoreFactory
import com.yoke.gainful.datastore.AccountImportDataSource
import com.yoke.gainful.datastore.AccountMigrationDataSource
import com.yoke.gainful.datastore.AccountSettingsDataSource
import com.yoke.gainful.datastore.AccountSyncDataSource
import com.yoke.gainful.datastore.AccountWatchlistDataSource

/**
 * All account-owned data access for one account. The account id is explicit and immutable for the
 * lifetime of this scope; no DAO or repository reads a global active account.
 */
class AccountDataScope(
    override val accountId: String,
    val dataStore: AccountDataStore,
    val sync: AccountSyncDataSource,
    val settings: AccountSettingsRepository,
    val watchlist: WatchlistRepository,
    override val watchlistSync: WatchlistSyncStore,
    val imports: ImportRepository,
    val transactions: TransactionRepository,
    val syncQueue: SyncQueueRepository,
    val pnlCache: PnlCacheRepository,
    val migration: TransactionMigrationStore,
    val dataManager: AccountDataManager,
) : WatchlistSyncScope

class AccountDataScopeFactory(
    private val accountDataStoreFactory: AccountDataStoreFactory,
    private val transactionDao: TransactionDao,
    private val syncQueueDao: SyncQueueDao,
    private val pnlCacheDao: PnlCacheDao,
    private val transactionMigrationDao: TransactionMigrationDao,
) {
    fun create(accountId: String): AccountDataScope {
        val dataStore = accountDataStoreFactory.forAccount(accountId)
        val settingsSource = AccountSettingsDataSource(dataStore)
        val watchlistSource = AccountWatchlistDataSource(dataStore)
        val importSource = AccountImportDataSource(dataStore)
        val syncSource = AccountSyncDataSource(dataStore)
        val migrationSource = AccountMigrationDataSource(dataStore)
        val migration = AccountTransactionMigrationStore(transactionMigrationDao, migrationSource, accountId)
        val watchlistSync = AccountWatchlistSyncStore(watchlistSource)
        val dataManager =
            AccountDataManager(
                accountId = accountId,
                accountDataStore = dataStore,
                transactionDao = transactionDao,
                syncQueueDao = syncQueueDao,
                pnlCacheDao = pnlCacheDao,
                watchlistDataSource = watchlistSource,
                importDataSource = importSource,
                syncDataSource = syncSource,
                migrationDataHandler = migration,
            )
        return AccountDataScope(
            accountId = accountId,
            dataStore = dataStore,
            sync = syncSource,
            settings = OfflineAccountSettingsRepository(settingsSource),
            watchlist = OfflineAccountWatchlistRepository(watchlistSource),
            watchlistSync = watchlistSync,
            imports = OfflineAccountImportRepository(importSource),
            transactions = OfflineTransactionRepository(transactionDao, accountId),
            syncQueue = OfflineSyncQueueRepository(syncQueueDao, accountId),
            pnlCache = OfflinePnlCacheRepository(pnlCacheDao, accountId),
            migration = migration,
            dataManager = dataManager,
        )
    }
}
