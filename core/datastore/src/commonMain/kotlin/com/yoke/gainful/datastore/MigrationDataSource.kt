package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.MigrationStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Persisted lifecycle of the one-time local transaction migration. */
enum class StoredMigrationStatus {
    UNINITIALIZED,
    PENDING,
    MIGRATING,
    COMPLETED,
}

data class StoredMigrationState(
    val status: StoredMigrationStatus = StoredMigrationStatus.UNINITIALIZED,
    val ownerUserId: String? = null,
)

/**
 * Persists the migration decision for the account that owns the local data. The state is
 * account-owned data and is cleared only through the user-confirmed account-data cleaner.
 */
class MigrationDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    val state: Flow<StoredMigrationState> =
        dataStore.data.map { data ->
            data.migration_state.toStoredState()
        }

    suspend fun getState(): StoredMigrationState = state.first()

    suspend fun setState(
        status: StoredMigrationStatus,
        ownerUserId: String?,
    ) {
        dataStore.updateData { data ->
            data.copy(
                migration_state =
                    MigrationStateProto(
                        status = status.ordinal,
                        owner_user_id = ownerUserId.orEmpty(),
                    ),
            )
        }
    }

    suspend fun clear() {
        dataStore.updateData { data ->
            data.copy(migration_state = MigrationStateProto())
        }
    }

    private fun MigrationStateProto?.toStoredState(): StoredMigrationState {
        if (this == null) return StoredMigrationState()
        val parsedStatus =
            StoredMigrationStatus.entries.getOrElse(status) {
                StoredMigrationStatus.UNINITIALIZED
            }
        return StoredMigrationState(
            status = parsedStatus,
            ownerUserId = owner_user_id.ifEmpty { null },
        )
    }
}
