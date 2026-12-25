package com.yoke.gainful.datastore

/**
 * Storage used by transaction sync for its cursor and the one-time legacy migration boundary.
 *
 * Production sync resolves both values from the active account's scoped store. The legacy
 * single-account implementation remains available for tests and migration compatibility.
 */
interface TransactionSyncDataSource {
    /** Whether [accountId] currently owns the data exposed by this source. */
    fun isAccountActive(accountId: String): Boolean

    suspend fun getTransactionCursor(): StoredTransactionCursor?

    suspend fun setTransactionCursor(
        userId: String,
        cursor: String,
    )

    suspend fun clearTransactionCursor()

    suspend fun getLegacyLastTransactionSyncTime(): Long

    suspend fun clearLegacyLastTransactionSyncTime()

    suspend fun getLastSyncAt(): Long

    suspend fun setLastSyncAt(time: Long)
}
