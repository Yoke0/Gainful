package com.yoke.gainful.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.model.TransactionEntity
import com.yoke.gainful.database.model.TransactionMigrationBackupEntity

@Dao
abstract class TransactionMigrationDao {
    @Query("SELECT * FROM transactions WHERE account_id = :accountId")
    abstract suspend fun getAllTransactions(accountId: String = LEGACY_ACCOUNT_ID): List<TransactionEntity>

    @Query("SELECT * FROM transaction_migration_backup WHERE account_id = :accountId")
    abstract suspend fun getBackup(accountId: String = LEGACY_ACCOUNT_ID): List<TransactionMigrationBackupEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM transaction_migration_backup WHERE account_id = :accountId)")
    abstract suspend fun hasBackup(accountId: String = LEGACY_ACCOUNT_ID): Boolean

    @Query("DELETE FROM transaction_migration_backup WHERE account_id = :accountId")
    abstract suspend fun deleteBackup(accountId: String = LEGACY_ACCOUNT_ID)

    /**
     * Clears local transactions that have no pending sync-queue operation. A row added while the
     * migration is running and still waiting to upload must stay local so the post-migration queue
     * push cannot lose it; it is still copied into the backup for recovery.
     */
    @Query(
        "DELETE FROM transactions WHERE account_id = :accountId AND id NOT IN (" +
            "SELECT entity_id FROM sync_queue WHERE account_id = :accountId AND entity_type = 'transaction')",
    )
    protected abstract suspend fun clearSyncedTransactions(accountId: String = LEGACY_ACCOUNT_ID)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertBackup(transactions: List<TransactionMigrationBackupEntity>)

    /**
     * Replaces the backup with the current local transactions and clears synced local rows in one
     * database transaction. Concurrent writes either commit before this block (and are backed up)
     * or after it (and remain in the local table); rows with pending queue work are kept local.
     */
    @Transaction
    open suspend fun backupAndClearTransactions(
        accountId: String = LEGACY_ACCOUNT_ID,
    ): List<TransactionEntity> {
        val local = getAllTransactions(accountId)
        deleteBackup(accountId)
        if (local.isNotEmpty()) {
            insertBackup(local.map { it.toBackupEntity() })
        }
        clearSyncedTransactions(accountId)
        return local
    }
}

private fun TransactionEntity.toBackupEntity() =
    TransactionMigrationBackupEntity(
        accountId = accountId,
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
