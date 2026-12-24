package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.LegacyAccountMigrationProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class LegacyAccountMigrationStatus {
    UNINITIALIZED,
    COMPLETED,
}

data class LegacyAccountMigrationState(
    val status: LegacyAccountMigrationStatus = LegacyAccountMigrationStatus.UNINITIALIZED,
    val ownerAccountId: String? = null,
    val completedAt: Long = 0L,
)

class LegacyAccountMigrationDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    val state: Flow<LegacyAccountMigrationState> =
        dataStore.data.map { data ->
            data.legacy_migration.toState()
        }

    suspend fun getState(): LegacyAccountMigrationState = state.first()

    suspend fun markCompleted(
        ownerAccountId: String,
        now: Long,
    ) {
        dataStore.updateData { data ->
            data.copy(
                legacy_migration =
                    LegacyAccountMigrationProto(
                        state = LegacyAccountMigrationStatus.COMPLETED.ordinal,
                        owner_account_id = ownerAccountId,
                        completed_at = now,
                    ),
            )
        }
    }

    suspend fun clear() {
        dataStore.updateData { data ->
            data.copy(legacy_migration = LegacyAccountMigrationProto())
        }
    }

    private fun LegacyAccountMigrationProto?.toState(): LegacyAccountMigrationState {
        if (this == null) return LegacyAccountMigrationState()
        return LegacyAccountMigrationState(
            status =
                if (state > 0) {
                    LegacyAccountMigrationStatus.COMPLETED
                } else {
                    LegacyAccountMigrationStatus.UNINITIALIZED
                },
            ownerAccountId = owner_account_id.ifEmpty { null },
            completedAt = completed_at,
        )
    }
}
