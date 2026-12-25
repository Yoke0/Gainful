package com.yoke.gainful.datastore

import com.yoke.gainful.proto.SyncStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class AccountSyncDataSource(
    private val accountDataStore: AccountDataStore,
) : TransactionSyncDataSource {
    override fun isAccountActive(accountId: String): Boolean = accountDataStore.accountId == accountId

    val transactionCursor: Flow<StoredTransactionCursor?> =
        accountDataStore.data.map { data ->
            val sync = data.sync_state ?: return@map null
            if (sync.transaction_cursor.isEmpty() && sync.transaction_cursor_user_id.isEmpty()) {
                null
            } else {
                // A half-written cursor/owner pair is surfaced so the sync service treats it as
                // invalid and asks for a resync instead of silently falling back to a full pull.
                StoredTransactionCursor(
                    cursor = sync.transaction_cursor,
                    userId = sync.transaction_cursor_user_id,
                )
            }
        }

    /** Display-only timestamp of the last successful transaction sync. */
    val lastSyncAt: Flow<Long> =
        accountDataStore.data.map { data ->
            data.sync_state?.last_sync_at ?: 0L
        }

    override suspend fun getTransactionCursor(): StoredTransactionCursor? = transactionCursor.first()

    /** Stores the cursor with the owning account id so they can never diverge. */
    suspend fun setTransactionCursor(cursor: String) {
        accountDataStore.update { data ->
            val sync = data.sync_state ?: SyncStateProto()
            data.copy(
                sync_state =
                    sync.copy(
                        transaction_cursor = cursor,
                        transaction_cursor_user_id = accountDataStore.accountId,
                    ),
            )
        }
    }

    override suspend fun setTransactionCursor(
        userId: String,
        cursor: String,
    ) {
        require(userId == accountDataStore.accountId) {
            "Cursor owner $userId does not match account ${accountDataStore.accountId}"
        }
        setTransactionCursor(cursor)
    }

    override suspend fun clearTransactionCursor() {
        accountDataStore.update { data ->
            val sync = data.sync_state ?: SyncStateProto()
            data.copy(
                sync_state =
                    sync.copy(
                        transaction_cursor = "",
                        transaction_cursor_user_id = "",
                    ),
            )
        }
    }

    override suspend fun getLegacyLastTransactionSyncTime(): Long =
        accountDataStore.data.first().sync_state?.last_transaction_sync_time ?: 0L

    override suspend fun clearLegacyLastTransactionSyncTime() {
        accountDataStore.update { data ->
            val sync = data.sync_state ?: SyncStateProto()
            data.copy(sync_state = sync.copy(last_transaction_sync_time = 0L))
        }
    }

    override suspend fun getLastSyncAt(): Long = lastSyncAt.first()

    override suspend fun setLastSyncAt(time: Long) {
        accountDataStore.update { data ->
            val sync = data.sync_state ?: SyncStateProto()
            data.copy(sync_state = sync.copy(last_sync_at = time))
        }
    }

    /** Clears all transaction sync state for this account. */
    suspend fun clearSyncState() {
        accountDataStore.update { data ->
            val sync = data.sync_state ?: SyncStateProto()
            data.copy(
                sync_state =
                    sync.copy(
                        last_transaction_sync_time = 0L,
                        transaction_cursor = "",
                        transaction_cursor_user_id = "",
                        last_sync_at = 0L,
                    ),
            )
        }
    }
}
