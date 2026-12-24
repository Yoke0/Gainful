package com.yoke.gainful.datastore

import com.yoke.gainful.proto.MigrationStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class AccountMigrationDataSource(
    private val accountDataStore: AccountDataStore,
) {
    val state: Flow<StoredMigrationState> =
        accountDataStore.data.map { data ->
            data.migration_state.toStoredState()
        }

    suspend fun getState(): StoredMigrationState = state.first()

    suspend fun setState(
        status: StoredMigrationStatus,
        ownerUserId: String? = accountDataStore.accountId,
    ) {
        accountDataStore.update { data ->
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
        accountDataStore.update { data ->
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
