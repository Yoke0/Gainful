package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.proto.AppSettingsProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.ImportStateProto
import com.yoke.gainful.proto.SyncStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ImportDataSourceTest {
    @Test
    fun missingImportState_usesDefaults() =
        runTest {
            val source = ImportDataSource(MemoryDataStore(GainfulDataProto()))

            assertEquals(LastImportSummary(), source.lastImport.first())
        }

    @Test
    fun clear_resetsLastImportAndPreservesOtherState() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        import_state =
                            ImportStateProto(
                                last_import_at = 123_456L,
                                last_import_file_name = "trades.csv",
                                last_import_count = 12,
                                last_import_skipped = 2,
                            ),
                        app_settings = AppSettingsProto(refresh_minutes = 10),
                        sync_state = SyncStateProto(last_transaction_sync_time = 42L),
                    ),
                )
            val source = ImportDataSource(store)
            assertEquals(123_456L, source.lastImport.first().at)

            source.clear()

            assertEquals(LastImportSummary(), source.lastImport.first())
            assertEquals(10, SettingsDataSource(store).appSettings.first().refreshMinutes)
            assertEquals(42L, SyncDataSource(store).lastTransactionSyncTime.first())
        }

    @Test
    fun clear_onMissingImportState_keepsDefaults() =
        runTest {
            val source = ImportDataSource(MemoryDataStore(GainfulDataProto()))

            source.clear()

            assertEquals(LastImportSummary(), source.lastImport.first())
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
