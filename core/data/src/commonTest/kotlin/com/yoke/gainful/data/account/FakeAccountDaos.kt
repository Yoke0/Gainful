package com.yoke.gainful.data.account

import com.yoke.gainful.database.dao.PnlCacheDao
import com.yoke.gainful.database.dao.SyncQueueDao
import com.yoke.gainful.database.dao.TransactionDao
import com.yoke.gainful.database.dao.TransactionMigrationDao
import com.yoke.gainful.database.model.PnlCacheEntity
import com.yoke.gainful.database.model.SyncQueueEntity
import com.yoke.gainful.database.model.TransactionEntity
import com.yoke.gainful.database.model.TransactionMigrationBackupEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeTransactionDao : TransactionDao {
    override fun getAll(accountId: String): Flow<List<TransactionEntity>> = MutableStateFlow(emptyList())

    override fun getByAssetId(
        assetId: String,
        accountId: String,
    ): Flow<List<TransactionEntity>> = MutableStateFlow(emptyList())

    override suspend fun getAllList(accountId: String): List<TransactionEntity> = emptyList()

    override suspend fun getAllByDateRange(
        startDate: Long,
        endDate: Long,
        accountId: String,
    ): List<TransactionEntity> = emptyList()

    override suspend fun getById(
        id: String,
        accountId: String,
    ): TransactionEntity? = null

    override suspend fun insert(transaction: TransactionEntity) = Unit

    override suspend fun insertAll(transactions: List<TransactionEntity>) = Unit

    override suspend fun deleteById(
        id: String,
        accountId: String,
    ) = Unit

    override suspend fun deleteByIds(
        ids: List<String>,
        accountId: String,
    ) = Unit

    override suspend fun deleteAll(accountId: String) = Unit

    override suspend fun updateServerUpdatedAt(
        id: String,
        updatedAt: Long,
        accountId: String,
    ) = Unit

    override suspend fun enqueueCreate(
        id: String,
        createdAt: Long,
        accountId: String,
    ) = Unit

    override suspend fun hasAny(accountId: String): Boolean = false
}

internal class FakeSyncQueueDao : SyncQueueDao {
    override suspend fun getAll(accountId: String): List<SyncQueueEntity> = emptyList()

    override suspend fun count(accountId: String): Int = 0

    override suspend fun countByEntity(
        entityType: String,
        entityId: String,
        operation: String,
        accountId: String,
    ): Int = 0

    override suspend fun insert(item: SyncQueueEntity) = Unit

    override suspend fun deleteById(
        id: Int,
        accountId: String,
    ) = Unit

    override suspend fun deleteByEntity(
        entityType: String,
        entityId: String,
        operation: String,
        accountId: String,
    ) = Unit

    override suspend fun deleteByEntityId(
        entityType: String,
        entityId: String,
        accountId: String,
    ) = Unit

    override suspend fun deleteAll(accountId: String) = Unit

    override suspend fun updateRetry(
        id: Int,
        retryCount: Int,
        nextAttemptAt: Long,
        failedAt: Long?,
        accountId: String,
    ) = Unit

    override suspend fun resetRetryForEntity(
        entityType: String,
        entityId: String,
        operation: String,
        accountId: String,
    ) = Unit

    override suspend fun resetAllRetries(accountId: String) = Unit

    override suspend fun resetTransientRetries(accountId: String) = Unit
}

internal class FakePnlCacheDao : PnlCacheDao {
    override suspend fun getByDateRange(
        startDate: String,
        endDate: String,
        accountId: String,
    ): List<PnlCacheEntity> = emptyList()

    override suspend fun hasAny(accountId: String): Boolean = false

    override suspend fun insertAll(entities: List<PnlCacheEntity>) = Unit

    override suspend fun deleteAll(accountId: String) = Unit
}

internal class FakeTransactionMigrationDao : TransactionMigrationDao() {
    override suspend fun getAllTransactions(accountId: String): List<TransactionEntity> = emptyList()

    override suspend fun getBackup(accountId: String): List<TransactionMigrationBackupEntity> = emptyList()

    override suspend fun hasBackup(accountId: String): Boolean = false

    override suspend fun deleteBackup(accountId: String) = Unit

    override suspend fun clearSyncedTransactions(accountId: String) = Unit

    override suspend fun insertBackup(transactions: List<TransactionMigrationBackupEntity>) = Unit
}
