package com.yoke.gainful.data.account

import com.yoke.gainful.model.Transaction

enum class TransactionMigrationStatus {
    /** No migration decision has been made for this account yet. */
    UNINITIALIZED,

    /** Legacy local data was detected (or a previous migration was cancelled/failed). */
    PENDING,

    /** Backup exists and a migration may have been interrupted; recover before prompting. */
    MIGRATING,

    /** Legacy local data was migrated or there was nothing to migrate. */
    COMPLETED,
}

data class TransactionMigrationState(
    val status: TransactionMigrationStatus = TransactionMigrationStatus.UNINITIALIZED,
    val ownerUserId: String? = null,
)

/**
 * Persistent backup and status store for the one-time local transaction migration.
 *
 * It implements [MigrationDataHandler] so the user-confirmed account-data cleaner can remove
 * migration backups and status together with the other account-owned data.
 */
interface TransactionMigrationStore : MigrationDataHandler {
    suspend fun getState(): TransactionMigrationState

    suspend fun markPending(ownerUserId: String)

    suspend fun markMigrating(ownerUserId: String)

    suspend fun markCompleted(ownerUserId: String)

    suspend fun hasBackup(): Boolean

    /**
     * Atomically copies all local transactions into the Room backup table, replaces any older
     * backup, and clears local rows that have no pending sync-queue operation. Concurrent writes
     * either land before the transaction (and are backed up) or after it (and are preserved);
     * unsynced rows with queued work stay local for the post-migration queue push.
     */
    suspend fun backupAndClearTransactions(): List<Transaction>

    suspend fun getBackup(): List<Transaction>

    suspend fun deleteBackup()
}
