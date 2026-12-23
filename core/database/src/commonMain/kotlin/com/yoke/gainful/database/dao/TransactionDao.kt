package com.yoke.gainful.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.yoke.gainful.database.model.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY trade_date DESC")
    fun getAll(): Flow<List<TransactionEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM transactions)")
    suspend fun hasAny(): Boolean

    @Query("SELECT * FROM transactions WHERE asset_id = :assetId ORDER BY trade_date DESC")
    fun getByAssetId(assetId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY trade_date DESC")
    suspend fun getAllList(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE trade_date BETWEEN :startDate AND :endDate ORDER BY trade_date DESC")
    suspend fun getAllByDateRange(startDate: Long, endDate: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("UPDATE transactions SET updated_at = :updatedAt WHERE id = :id")
    suspend fun updateServerUpdatedAt(id: String, updatedAt: Long)

    @Query(
        "INSERT INTO sync_queue (entity_type, entity_id, operation, created_at, retry_count, next_attempt_at, failed_at) " +
            "SELECT 'transaction', :id, 'CREATE', :createdAt, 0, 0, NULL " +
            "WHERE NOT EXISTS (" +
            "SELECT 1 FROM sync_queue WHERE entity_type = 'transaction' AND entity_id = :id AND operation = 'CREATE')",
    )
    suspend fun enqueueCreate(id: String, createdAt: Long)

    /**
     * Local transaction + CREATE outbox row in one database transaction, so a crash cannot leave
     * an unqueued local-only row.
     */
    @Transaction
    suspend fun insertWithCreateQueue(transaction: TransactionEntity, createdAt: Long) {
        insert(transaction)
        enqueueCreate(transaction.id, createdAt)
    }

    @Transaction
    suspend fun insertAllWithCreateQueue(transactions: List<TransactionEntity>, createdAt: Long) {
        if (transactions.isEmpty()) return
        insertAll(transactions)
        transactions.forEach { enqueueCreate(it.id, createdAt) }
    }
}
