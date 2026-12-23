package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.AccountStateProto
import com.yoke.gainful.proto.AppSettingsProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.SyncStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccountStateDataSourceTest {
    @Test
    fun missingAccountState_readsAsNull() =
        runTest {
            val source = AccountStateDataSource(MemoryDataStore(GainfulDataProto()))

            assertNull(source.lastUserId.first())
            assertNull(source.getLastUserId())
        }

    @Test
    fun setLastUserId_persistsAcrossReloadWithoutTouchingOtherState() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        app_settings = AppSettingsProto(refresh_minutes = 10),
                        sync_state = SyncStateProto(last_transaction_sync_time = 42L),
                    ),
                )
            val source = AccountStateDataSource(store)

            source.setLastUserId("user-1")

            assertEquals("user-1", source.lastUserId.first())
            assertEquals("user-1", source.getLastUserId())
            val reloaded = AccountStateDataSource(MemoryDataStore(store.data.first()))
            assertEquals("user-1", reloaded.getLastUserId())
            assertEquals(10, SettingsDataSource(store).appSettings.first().refreshMinutes)
            assertEquals(42L, SyncDataSource(store).lastTransactionSyncTime.first())
        }

    @Test
    fun emptyLastUserId_mapsToNull() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto(account_state = AccountStateProto(last_user_id = "")))
            val source = AccountStateDataSource(store)

            assertNull(source.lastUserId.first())
            assertNull(source.getLastUserId())

            source.setLastUserId("user-1")
            source.setLastUserId("")
            assertNull(source.lastUserId.first())
        }

    @Test
    fun clearLastUserId_resetsOnlyAccountState() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        account_state = AccountStateProto(last_user_id = "user-1"),
                        app_settings = AppSettingsProto(refresh_minutes = 10),
                    ),
                )
            val source = AccountStateDataSource(store)

            source.clearLastUserId()

            assertNull(source.lastUserId.first())
            assertNull(source.getLastUserId())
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
