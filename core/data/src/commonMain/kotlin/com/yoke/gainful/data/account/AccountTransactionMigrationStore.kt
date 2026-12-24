package com.yoke.gainful.data.account

import com.yoke.gainful.data.model.toDomain
import com.yoke.gainful.database.dao.TransactionMigrationDao
import com.yoke.gainful.datastore.AccountMigrationDataSource
import com.yoke.gainful.datastore.StoredMigrationStatus
import com.yoke.gainful.model.Transaction

internal class AccountTransactionMigrationStore(
    private val migrationDao: TransactionMigrationDao,
    private val migrationDataSource: AccountMigrationDataSource,
    private val accountId: String,
) : TransactionMigrationStore {
    override suspend fun getState(): TransactionMigrationState {
        val stored = migrationDataSource.getState()
        return TransactionMigrationState(
            status = stored.status.toDomain(),
            ownerUserId = stored.ownerUserId,
        )
    }

    override suspend fun markPending(ownerUserId: String) {
        migrationDataSource.setState(StoredMigrationStatus.PENDING, ownerUserId)
    }

    override suspend fun markMigrating(ownerUserId: String) {
        migrationDataSource.setState(StoredMigrationStatus.MIGRATING, ownerUserId)
    }

    override suspend fun markCompleted(ownerUserId: String) {
        migrationDataSource.setState(StoredMigrationStatus.COMPLETED, ownerUserId)
    }

    override suspend fun hasBackup(): Boolean = migrationDao.hasBackup(accountId)

    override suspend fun backupAndClearTransactions(): List<Transaction> =
        migrationDao.backupAndClearTransactions(accountId).map { it.toDomain() }

    override suspend fun getBackup(): List<Transaction> =
        migrationDao.getBackup(accountId).map { it.toDomain() }

    override suspend fun deleteBackup() {
        migrationDao.deleteBackup(accountId)
    }

    override suspend fun hasMigrationData(): Boolean {
        if (migrationDao.hasBackup(accountId)) return true
        return when (migrationDataSource.getState().status) {
            StoredMigrationStatus.PENDING, StoredMigrationStatus.MIGRATING -> true
            StoredMigrationStatus.UNINITIALIZED, StoredMigrationStatus.COMPLETED -> false
        }
    }

    override suspend fun clearMigrationData() {
        migrationDataSource.clear()
        migrationDao.deleteBackup(accountId)
    }
}

private fun StoredMigrationStatus.toDomain(): TransactionMigrationStatus =
    when (this) {
        StoredMigrationStatus.UNINITIALIZED -> TransactionMigrationStatus.UNINITIALIZED
        StoredMigrationStatus.PENDING -> TransactionMigrationStatus.PENDING
        StoredMigrationStatus.MIGRATING -> TransactionMigrationStatus.MIGRATING
        StoredMigrationStatus.COMPLETED -> TransactionMigrationStatus.COMPLETED
    }
