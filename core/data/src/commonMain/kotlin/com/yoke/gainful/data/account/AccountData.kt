package com.yoke.gainful.data.account

data class AccountDataSnapshot(
    val hasTransactions: Boolean = false,
    val pendingSyncCount: Int = 0,
    val hasWatchlist: Boolean = false,
    val hasPnlCache: Boolean = false,
    val hasImportSummary: Boolean = false,
    val hasSyncCursor: Boolean = false,
    val hasMigrationData: Boolean = false,
) {
    val hasPendingSyncQueue: Boolean
        get() = pendingSyncCount > 0

    val hasAccountData: Boolean
        get() =
            hasTransactions ||
                pendingSyncCount > 0 ||
                hasWatchlist ||
                hasPnlCache ||
                hasImportSummary ||
                hasSyncCursor ||
                hasMigrationData
}

interface AccountDataChecker {
    suspend fun snapshot(): AccountDataSnapshot
}

interface AccountDataCleaner {
    suspend fun clearAccountData()
}

/**
 * Reserved hook for P5 migration backup/state. P4 binds [NoOpMigrationDataHandler];
 * P5 replaces it with the real migration store implementation.
 */
interface MigrationDataHandler {
    suspend fun hasMigrationData(): Boolean

    suspend fun clearMigrationData()
}

object NoOpMigrationDataHandler : MigrationDataHandler {
    override suspend fun hasMigrationData(): Boolean = false

    override suspend fun clearMigrationData() = Unit
}
