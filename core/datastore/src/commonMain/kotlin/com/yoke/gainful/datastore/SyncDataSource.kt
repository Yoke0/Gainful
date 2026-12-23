package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.SyncStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Opaque incremental sync cursor paired with the account that owns it. */
data class StoredTransactionCursor(
    val cursor: String,
    val userId: String,
)

class SyncDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    val transactionCursor: Flow<StoredTransactionCursor?> =
        dataStore.data.map { data ->
            val sync = data.sync_state ?: return@map null
            if (sync.transaction_cursor.isEmpty() && sync.transaction_cursor_user_id.isEmpty()) {
                null
            } else {
                // A half-written cursor/owner pair is surfaced as a stored cursor so the sync
                // service treats it as an invalid cursor (prompting for resync) instead of
                // silently falling back to a full pull.
                StoredTransactionCursor(
                    cursor = sync.transaction_cursor,
                    userId = sync.transaction_cursor_user_id,
                )
            }
        }

    /** Display-only timestamp of the last successful transaction sync. */
    val lastSyncAt: Flow<Long> =
        dataStore.data.map { data ->
            data.sync_state?.last_sync_at ?: 0L
        }

    suspend fun getTransactionCursor(): StoredTransactionCursor? = transactionCursor.first()

    /** Stores the cursor and its owning user id in one update so they can never diverge. */
    suspend fun setTransactionCursor(
        userId: String,
        cursor: String,
    ) {
        dataStore.updateData { data ->
            val sync = data.sync_state ?: SyncStateProto()
            data.copy(
                sync_state =
                    sync.copy(
                        transaction_cursor = cursor,
                        transaction_cursor_user_id = userId,
                    ),
            )
        }
    }

    suspend fun clearTransactionCursor() {
        dataStore.updateData { data ->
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

    /** Legacy device-clock sync boundary, kept only so the migration can detect legacy data. */
    suspend fun getLegacyLastTransactionSyncTime(): Long =
        dataStore.data.first().sync_state?.last_transaction_sync_time ?: 0L

    suspend fun clearLegacyLastTransactionSyncTime() {
        dataStore.updateData { data ->
            val sync = data.sync_state ?: SyncStateProto()
            data.copy(sync_state = sync.copy(last_transaction_sync_time = 0L))
        }
    }

    suspend fun getLastSyncAt(): Long = lastSyncAt.first()

    suspend fun setLastSyncAt(time: Long) {
        dataStore.updateData { data ->
            val sync = data.sync_state ?: SyncStateProto()
            data.copy(sync_state = sync.copy(last_sync_at = time))
        }
    }

    /** Clears all transaction sync state (cursor, owner, legacy boundary, display timestamp). */
    suspend fun clearSyncState() {
        dataStore.updateData { data ->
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
