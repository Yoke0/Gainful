package com.yoke.gainful.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.model.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE account_id = :accountId ORDER BY trade_date DESC")
    fun getAll(accountId: String = LEGACY_ACCOUNT_ID): Flow<List<TransactionEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE account_id = :accountId)")
    suspend fun hasAny(accountId: String = LEGACY_ACCOUNT_ID): Boolean

    @Query(
        "SELECT * FROM transactions WHERE account_id = :accountId AND asset_id = :assetId " +
            "ORDER BY trade_date DESC",
    )
    fun getByAssetId(
        assetId: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    ): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE account_id = :accountId ORDER BY trade_date DESC")
    suspend fun getAllList(accountId: String = LEGACY_ACCOUNT_ID): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE account_id = :accountId " +
            "AND trade_date BETWEEN :startDate AND :endDate ORDER BY trade_date DESC",
    )
    suspend fun getAllByDateRange(
        startDate: Long,
        endDate: Long,
        accountId: String = LEGACY_ACCOUNT_ID,
    ): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE account_id = :accountId AND id = :id")
    suspend fun getById(
        id: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    ): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE account_id = :accountId AND id = :id")
    suspend fun deleteById(
        id: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    )

    @Query("DELETE FROM transactions WHERE account_id = :accountId AND id IN (:ids)")
    suspend fun deleteByIds(
        ids: List<String>,
        accountId: String = LEGACY_ACCOUNT_ID,
    )

    @Query("DELETE FROM transactions WHERE account_id = :accountId")
    suspend fun deleteAll(accountId: String = LEGACY_ACCOUNT_ID)

    @Query("UPDATE transactions SET updated_at = :updatedAt WHERE account_id = :accountId AND id = :id")
    suspend fun updateServerUpdatedAt(
        id: String,
        updatedAt: Long,
        accountId: String = LEGACY_ACCOUNT_ID,
    )

    @Query(
        "INSERT INTO sync_queue (account_id, entity_type, entity_id, operation, created_at, retry_count, next_attempt_at, failed_at) " +
            "SELECT :accountId, 'transaction', :id, 'CREATE', :createdAt, 0, 0, NULL " +
            "WHERE NOT EXISTS (" +
            "SELECT 1 FROM sync_queue WHERE account_id = :accountId " +
            "AND entity_type = 'transaction' AND entity_id = :id AND operation = 'CREATE')",
    )
    suspend fun enqueueCreate(
        id: String,
        createdAt: Long,
        accountId: String = LEGACY_ACCOUNT_ID,
    )

    /**
     * Local transaction + CREATE outbox row in one database transaction, so a crash cannot leave
     * an unqueued local-only row.
     */
    @Transaction
    suspend fun insertWithCreateQueue(transaction: TransactionEntity, createdAt: Long) {
        insert(transaction)
        enqueueCreate(transaction.id, createdAt, transaction.accountId)
    }

    @Transaction
    suspend fun insertAllWithCreateQueue(transactions: List<TransactionEntity>, createdAt: Long) {
        if (transactions.isEmpty()) return
        insertAll(transactions)
        transactions.forEach { enqueueCreate(it.id, createdAt, it.accountId) }
    }
}
