package com.yoke.gainful.data.account

import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.ImportRepository
import com.yoke.gainful.data.repository.PnlCacheRepository
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.WatchlistRepository
import com.yoke.gainful.datastore.StoredTransactionCursor
import com.yoke.gainful.datastore.TransactionSyncDataSource
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.WatchlistEntry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Session-bound adapters for legacy feature code. They resolve the current account at call time
 * and fail closed when no session scope exists.
 */
internal class ActiveTransactionRepository(
    private val provider: AccountDataScopeProvider,
) : TransactionRepository {
    override fun getTransactions(): Flow<List<Transaction>> = provider.require().transactions.getTransactions()

    override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> =
        provider.require().transactions.getTransactionsByAssetId(assetId)

    override suspend fun getAllTransactions(): List<Transaction> = provider.require().transactions.getAllTransactions()

    override suspend fun getTransactionsByDateRange(
        startDate: Long,
        endDate: Long,
    ): List<Transaction> = provider.require().transactions.getTransactionsByDateRange(startDate, endDate)

    override suspend fun getTransactionById(id: String): Transaction? =
        provider.require().transactions.getTransactionById(id)

    override suspend fun insertTransaction(transaction: Transaction) =
        provider.require().transactions.insertTransaction(transaction)

    override suspend fun insertTransactions(transactions: List<Transaction>) =
        provider.require().transactions.insertTransactions(transactions)

    override suspend fun insertTransactionWithCreateQueue(transaction: Transaction) =
        provider.require().transactions.insertTransactionWithCreateQueue(transaction)

    override suspend fun insertTransactionsWithCreateQueue(transactions: List<Transaction>) =
        provider.require().transactions.insertTransactionsWithCreateQueue(transactions)

    override suspend fun deleteTransaction(id: String) = provider.require().transactions.deleteTransaction(id)

    override suspend fun deleteByIds(ids: List<String>) = provider.require().transactions.deleteByIds(ids)

    override suspend fun mergeServerTransactions(transactions: List<Transaction>) =
        provider.require().transactions.mergeServerTransactions(transactions)

    override suspend fun updateServerUpdatedAt(
        id: String,
        updatedAt: Long,
    ) = provider.require().transactions.updateServerUpdatedAt(id, updatedAt)
}

internal class ActiveSyncQueueRepository(
    private val provider: AccountDataScopeProvider,
) : SyncQueueRepository {
    override suspend fun getAll() = provider.require().syncQueue.getAll()

    override suspend fun enqueue(
        entityType: String,
        entityId: String,
        operation: String,
    ) = provider.require().syncQueue.enqueue(entityType, entityId, operation)

    override suspend fun remove(id: Int) = provider.require().syncQueue.remove(id)

    override suspend fun removeByEntityId(
        entityType: String,
        entityId: String,
    ) = provider.require().syncQueue.removeByEntityId(entityType, entityId)

    override suspend fun deleteAll() = provider.require().syncQueue.deleteAll()

    override suspend fun recordRetry(
        id: Int,
        retryCount: Int,
        nextAttemptAt: Long,
        failedAt: Long?,
    ) = provider.require().syncQueue.recordRetry(id, retryCount, nextAttemptAt, failedAt)

    override suspend fun resetRetries() = provider.require().syncQueue.resetRetries()

    override suspend fun resetTransientRetries() = provider.require().syncQueue.resetTransientRetries()
}

internal class ActiveTransactionSyncDataSource(
    private val provider: AccountDataScopeProvider,
) : TransactionSyncDataSource {
    override fun isAccountActive(accountId: String): Boolean = provider.current.value?.accountId == accountId

    override suspend fun getTransactionCursor(): StoredTransactionCursor? =
        provider.require().sync.getTransactionCursor()

    override suspend fun setTransactionCursor(
        userId: String,
        cursor: String,
    ) = provider.require().sync.setTransactionCursor(userId, cursor)

    override suspend fun clearTransactionCursor() = provider.require().sync.clearTransactionCursor()

    override suspend fun getLegacyLastTransactionSyncTime(): Long =
        provider.require().sync.getLegacyLastTransactionSyncTime()

    override suspend fun clearLegacyLastTransactionSyncTime() =
        provider.require().sync.clearLegacyLastTransactionSyncTime()

    override suspend fun getLastSyncAt(): Long = provider.require().sync.getLastSyncAt()

    override suspend fun setLastSyncAt(time: Long) = provider.require().sync.setLastSyncAt(time)
}

internal class ActivePnlCacheRepository(
    private val provider: AccountDataScopeProvider,
) : PnlCacheRepository {
    override suspend fun getDailyPnl(
        startDate: String,
        endDate: String,
    ) = provider.require().pnlCache.getDailyPnl(startDate, endDate)

    override suspend fun saveDailyPnl(dailyPnl: Map<String, Double>) =
        provider.require().pnlCache.saveDailyPnl(dailyPnl)

    override suspend fun clear() = provider.require().pnlCache.clear()
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class ActiveWatchlistRepository(
    private val provider: AccountDataScopeProvider,
) : WatchlistRepository {
    override val entries: Flow<List<WatchlistEntry>> =
        provider.current.flatMapLatest { scope ->
            scope?.watchlist?.entries ?: flowOf(emptyList())
        }

    override suspend fun add(quoteId: String) = provider.require().watchlist.add(quoteId)

    override suspend fun remove(quoteId: String) = provider.require().watchlist.remove(quoteId)

    override suspend fun setOrder(quoteIds: List<String>) = provider.require().watchlist.setOrder(quoteIds)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class ActiveImportRepository(
    private val provider: AccountDataScopeProvider,
) : ImportRepository {
    override val lastImport: Flow<LastImportSummary> =
        provider.current.flatMapLatest { scope ->
            scope?.imports?.lastImport ?: flowOf(LastImportSummary())
        }

    override suspend fun setLastImport(summary: LastImportSummary) =
        provider.require().imports.setLastImport(summary)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class ActiveAppSettingsRepository(
    private val provider: AccountDataScopeProvider,
) : AppSettingsRepository {
    override val appSettings: Flow<AppSettings> =
        provider.current.flatMapLatest { scope ->
            scope?.settings?.settings?.map { settings ->
                AppSettings(
                    refreshMinutes = settings.refreshMinutes,
                    openHour = settings.openHour,
                    openMinute = settings.openMinute,
                    closeHour = settings.closeHour,
                    closeMinute = settings.closeMinute,
                    gainLossColorScheme = settings.gainLossColorScheme,
                    lastExportAt = settings.lastExportAt,
                    lastQuoteRefreshAt = settings.lastQuoteRefreshAt,
                )
            } ?: flowOf(AppSettings())
        }

    override suspend fun setRefreshMinutes(minutes: Int) {
        provider.require().settings.setRefreshMinutes(minutes)
    }

    override suspend fun setOpenTime(
        hour: Int,
        minute: Int,
    ) {
        provider.require().settings.setOpenTime(hour, minute)
    }

    override suspend fun setCloseTime(
        hour: Int,
        minute: Int,
    ) {
        provider.require().settings.setCloseTime(hour, minute)
    }

    override suspend fun setGainLossColorScheme(scheme: GainLossColorScheme) {
        provider.require().settings.setGainLossColorScheme(scheme)
    }

    override suspend fun setLastExportAt(epochMillis: Long) {
        provider.require().settings.setLastExportAt(epochMillis)
    }

    override suspend fun setLastQuoteRefreshAt(epochMillis: Long) {
        provider.require().settings.setLastQuoteRefreshAt(epochMillis)
    }
}

internal class ActiveTransactionMigrationStore(
    private val provider: AccountDataScopeProvider,
) : TransactionMigrationStore {
    override suspend fun getState() = provider.require().migration.getState()

    override suspend fun markPending(ownerUserId: String) = provider.require().migration.markPending(ownerUserId)

    override suspend fun markMigrating(ownerUserId: String) = provider.require().migration.markMigrating(ownerUserId)

    override suspend fun markCompleted(ownerUserId: String) = provider.require().migration.markCompleted(ownerUserId)

    override suspend fun hasBackup(): Boolean = provider.require().migration.hasBackup()

    override suspend fun backupAndClearTransactions(): List<Transaction> =
        provider.require().migration.backupAndClearTransactions()

    override suspend fun getBackup(): List<Transaction> = provider.require().migration.getBackup()

    override suspend fun deleteBackup() = provider.require().migration.deleteBackup()

    override suspend fun hasMigrationData(): Boolean = provider.require().migration.hasMigrationData()

    override suspend fun clearMigrationData() = provider.require().migration.clearMigrationData()
}

internal class ActiveAccountDataManager(
    private val provider: AccountDataScopeProvider,
) : AccountDataChecker, AccountDataCleaner {
    override suspend fun snapshot() = provider.require().dataManager.snapshot()

    override suspend fun clearAccountData() = provider.require().dataManager.clearAccountData()
}
