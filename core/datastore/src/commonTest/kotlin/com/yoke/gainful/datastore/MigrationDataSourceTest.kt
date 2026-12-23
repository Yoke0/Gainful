package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.AppSettingsProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.MigrationStateProto
import com.yoke.gainful.proto.SyncStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MigrationDataSourceTest {
    @Test
    fun missingState_readsAsUninitialized() =
        runTest {
            val source = MigrationDataSource(MemoryDataStore(GainfulDataProto()))

            assertEquals(StoredMigrationState(), source.getState())
            assertEquals(StoredMigrationState(), source.state.first())
        }

    @Test
    fun state_roundTripsAcrossReloadAndPreservesOtherState() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        app_settings = AppSettingsProto(refresh_minutes = 10),
                        sync_state = SyncStateProto(last_sync_at = 42L),
                    ),
                )
            val source = MigrationDataSource(store)

            source.setState(StoredMigrationStatus.MIGRATING, "user-1")

            val expected = StoredMigrationState(StoredMigrationStatus.MIGRATING, "user-1")
            assertEquals(expected, source.getState())
            assertEquals(expected, source.state.first())
            val reloaded = MigrationDataSource(MemoryDataStore(store.data.first()))
            assertEquals(expected, reloaded.getState())
            assertEquals(10, SettingsDataSource(store).appSettings.first().refreshMinutes)
            assertEquals(42L, SyncDataSource(store).getLastSyncAt())
        }

    @Test
    fun unknownPersistedStatus_fallsBackToUninitialized() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto(migration_state = MigrationStateProto(status = 99, owner_user_id = "user-1")))
            val source = MigrationDataSource(store)

            assertEquals(StoredMigrationState(StoredMigrationStatus.UNINITIALIZED, "user-1"), source.getState())
        }

    @Test
    fun clear_resetsMigrationStateOnly() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        migration_state = MigrationStateProto(status = 3, owner_user_id = "user-1"),
                        app_settings = AppSettingsProto(refresh_minutes = 10),
                    ),
                )
            val source = MigrationDataSource(store)

            source.clear()

            assertEquals(StoredMigrationState(), source.getState())
            assertNull(source.getState().ownerUserId)
            assertEquals(10, SettingsDataSource(store).appSettings.first().refreshMinutes)
        }

    private class MemoryDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto {
            val updated = transform(state.value)
            // Exercise on-disk protobuf encoding rather than only copying in-memory values.
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }
}
