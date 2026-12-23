package com.yoke.gainful.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.yoke.gainful.database.model.TransactionEntity
import com.yoke.gainful.database.model.TransactionMigrationBackupEntity

@Dao
abstract class TransactionMigrationDao {
    @Query("SELECT * FROM transactions")
    abstract suspend fun getAllTransactions(): List<TransactionEntity>

    @Query("SELECT * FROM transaction_migration_backup")
    abstract suspend fun getBackup(): List<TransactionMigrationBackupEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM transaction_migration_backup)")
    abstract suspend fun hasBackup(): Boolean

    @Query("DELETE FROM transaction_migration_backup")
    abstract suspend fun deleteBackup()

    /**
     * Clears local transactions that have no pending sync-queue operation. A row added while the
     * migration is running and still waiting to upload must stay local so the post-migration queue
     * push cannot lose it; it is still copied into the backup for recovery.
     */
    @Query(
        "DELETE FROM transactions WHERE id NOT IN (" +
            "SELECT entity_id FROM sync_queue WHERE entity_type = 'transaction')",
    )
    protected abstract suspend fun clearSyncedTransactions()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertBackup(transactions: List<TransactionMigrationBackupEntity>)

    /**
     * Replaces the backup with the current local transactions and clears synced local rows in one
     * database transaction. Concurrent writes either commit before this block (and are backed up)
     * or after it (and remain in the local table); rows with pending queue work are kept local.
     */
    @Transaction
    open suspend fun backupAndClearTransactions(): List<TransactionEntity> {
        val local = getAllTransactions()
        deleteBackup()
        if (local.isNotEmpty()) {
            insertBackup(local.map { it.toBackupEntity() })
        }
        clearSyncedTransactions()
        return local
    }
}

private fun TransactionEntity.toBackupEntity() =
    TransactionMigrationBackupEntity(
        id = id,
        assetId = assetId,
        type = type,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = tradeDate,
        timestamp = timestamp,
        updatedAt = updatedAt,
    )
