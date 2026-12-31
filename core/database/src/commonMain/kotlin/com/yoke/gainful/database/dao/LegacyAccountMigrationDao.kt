package com.yoke.gainful.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction

/**
 * Moves the pre-account rows from the reserved legacy owner to the resolved account. The caller
 * must not overwrite an account that already owns rows.
 */
@Dao
interface LegacyAccountMigrationDao {
    @Query(
        "SELECT EXISTS(SELECT 1 FROM transactions WHERE account_id = :accountId) " +
            "OR EXISTS(SELECT 1 FROM sync_queue WHERE account_id = :accountId) " +
            "OR EXISTS(SELECT 1 FROM pnl_cache WHERE account_id = :accountId) " +
            "OR EXISTS(SELECT 1 FROM transaction_migration_backup WHERE account_id = :accountId)",
    )
    suspend fun hasAnyAccountData(accountId: String): Boolean

    @Query("UPDATE transactions SET account_id = :toAccountId WHERE account_id = :fromAccountId")
    suspend fun moveTransactions(
        fromAccountId: String,
        toAccountId: String,
    )

    @Query("UPDATE sync_queue SET account_id = :toAccountId WHERE account_id = :fromAccountId")
    suspend fun moveSyncQueue(
        fromAccountId: String,
        toAccountId: String,
    )

    @Query("UPDATE pnl_cache SET account_id = :toAccountId WHERE account_id = :fromAccountId")
    suspend fun movePnlCache(
        fromAccountId: String,
        toAccountId: String,
    )

    @Query("UPDATE transaction_migration_backup SET account_id = :toAccountId WHERE account_id = :fromAccountId")
    suspend fun moveMigrationBackup(
        fromAccountId: String,
        toAccountId: String,
    )

    /**
     * Returns false when the destination already has account data, in which case nothing is
     * changed and the caller must leave the legacy rows for explicit recovery.
     */
    @Transaction
    suspend fun moveAccountData(
        fromAccountId: String,
        toAccountId: String,
    ): Boolean {
        if (hasAnyAccountData(toAccountId)) return false
        moveTransactions(fromAccountId, toAccountId)
        moveSyncQueue(fromAccountId, toAccountId)
        movePnlCache(fromAccountId, toAccountId)
        moveMigrationBackup(fromAccountId, toAccountId)
        return true
    }

    @Query("DELETE FROM transactions WHERE account_id = :accountId")
    suspend fun deleteTransactions(accountId: String)

    @Query("DELETE FROM sync_queue WHERE account_id = :accountId")
    suspend fun deleteSyncQueue(accountId: String)

    @Query("DELETE FROM pnl_cache WHERE account_id = :accountId")
    suspend fun deletePnlCache(accountId: String)

    @Query("DELETE FROM transaction_migration_backup WHERE account_id = :accountId")
    suspend fun deleteMigrationBackup(accountId: String)

    @Transaction
    suspend fun deleteAccountData(accountId: String) {
        deleteTransactions(accountId)
        deleteSyncQueue(accountId)
        deletePnlCache(accountId)
        deleteMigrationBackup(accountId)
    }
}
