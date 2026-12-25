package com.yoke.gainful.data.account

data class AccountDataSnapshot(
    val hasTransactions: Boolean = false,
    val pendingSyncCount: Int = 0,
    val hasWatchlist: Boolean = false,
    val hasPnlCache: Boolean = false,
    val hasImportSummary: Boolean = false,
    val hasSyncCursor: Boolean = false,
    val hasMigrationData: Boolean = false,
    val hasPendingWatchlistChanges: Boolean = false,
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
                hasMigrationData ||
                hasPendingWatchlistChanges
}

interface AccountDataChecker {
    suspend fun snapshot(): AccountDataSnapshot
}

interface AccountDataCleaner {
    suspend fun clearAccountData()
}

/**
 * Account-owned migration backup/state hook backed by the Room backup table and the migration
 * proto state. It is cleared only through user-confirmed cleanup.
 */
interface MigrationDataHandler {
    suspend fun hasMigrationData(): Boolean

    suspend fun clearMigrationData()
}
