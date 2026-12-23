package com.yoke.gainful.data.account

import com.yoke.gainful.data.model.toDomain
import com.yoke.gainful.database.dao.TransactionMigrationDao
import com.yoke.gainful.datastore.MigrationDataSource
import com.yoke.gainful.datastore.StoredMigrationStatus
import com.yoke.gainful.model.Transaction

internal class DefaultTransactionMigrationStore(
    private val migrationDao: TransactionMigrationDao,
    private val migrationDataSource: MigrationDataSource,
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

    override suspend fun hasBackup(): Boolean = migrationDao.hasBackup()

    override suspend fun backupAndClearTransactions(): List<Transaction> =
        migrationDao.backupAndClearTransactions().map { it.toDomain() }

    override suspend fun getBackup(): List<Transaction> =
        migrationDao.getBackup().map { it.toDomain() }

    override suspend fun deleteBackup() {
        migrationDao.deleteBackup()
    }

    override suspend fun hasMigrationData(): Boolean {
        if (migrationDao.hasBackup()) return true
        // Only pending/in-progress migrations represent account data to preserve. A COMPLETED
        // marker is account-owned metadata cleared by clearMigrationData, but it must not keep
        // hasAccountData true forever after a normal migration.
        return when (migrationDataSource.getState().status) {
            StoredMigrationStatus.PENDING, StoredMigrationStatus.MIGRATING -> true
            StoredMigrationStatus.UNINITIALIZED, StoredMigrationStatus.COMPLETED -> false
        }
    }

    override suspend fun clearMigrationData() {
        migrationDataSource.clear()
        migrationDao.deleteBackup()
    }
}

private fun StoredMigrationStatus.toDomain(): TransactionMigrationStatus =
    when (this) {
        StoredMigrationStatus.UNINITIALIZED -> TransactionMigrationStatus.UNINITIALIZED
        StoredMigrationStatus.PENDING -> TransactionMigrationStatus.PENDING
        StoredMigrationStatus.MIGRATING -> TransactionMigrationStatus.MIGRATING
        StoredMigrationStatus.COMPLETED -> TransactionMigrationStatus.COMPLETED
    }
