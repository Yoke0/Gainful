package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.proto.AppSettingsProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.SyncStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsDataSourceTest {
    @Test
    fun missingSettings_useDefaultsAndNeverExported() =
        runTest {
            val source = SettingsDataSource(MemoryDataStore(GainfulDataProto()))
            assertEquals(AppSettings(), source.appSettings.first())
        }

    @Test
    fun legacySettings_preserveValuesAndDefaultMissingFields() =
        runTest {
            // Legacy proto3 scalars omitted zero values; absent fields still use the old defaults.
            val legacy = AppSettingsProto(refresh_minutes = 10, open_hour = 10, close_hour = 16)
            val decoded = AppSettingsProto.ADAPTER.decode(AppSettingsProto.ADAPTER.encode(legacy))
            val source = SettingsDataSource(MemoryDataStore(GainfulDataProto(app_settings = decoded)))
            assertEquals(AppSettings(refreshMinutes = 10, openHour = 10, closeHour = 16), source.appSettings.first())
        }

    @Test
    fun savedZeroTimes_surviveSerializationAndReload() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val source = SettingsDataSource(store)
            source.setOpenTime(12, 0)
            source.setCloseTime(0, 0)
            val reloaded = SettingsDataSource(MemoryDataStore(store.data.first()))
            assertEquals(12, reloaded.appSettings.first().openHour)
            assertEquals(0, reloaded.appSettings.first().openMinute)
            assertEquals(0, reloaded.appSettings.first().closeHour)
            assertEquals(0, reloaded.appSettings.first().closeMinute)
            source.setOpenTime(0, 0)
            assertEquals(0, source.appSettings.first().openHour)
            assertEquals(0, source.appSettings.first().openMinute)
        }

    @Test
    fun exportTimestamp_preservesPreferencesAndSyncState() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto(sync_state = SyncStateProto(last_transaction_sync_time = 42L)))
            val source = SettingsDataSource(store)
            source.setOpenTime(12, 0)
            source.setGainLossColorScheme(GainLossColorScheme.GREEN_UP)
            source.setLastExportAt(123_456L)
            assertEquals(123_456L, source.appSettings.first().lastExportAt)
            assertEquals(0, source.appSettings.first().openMinute)
            assertEquals(GainLossColorScheme.GREEN_UP, source.appSettings.first().gainLossColorScheme)
            assertEquals(42L, SyncDataSource(store).lastTransactionSyncTime.first())
            source.setRefreshMinutes(10)
            assertEquals(123_456L, SettingsDataSource(store).appSettings.first().lastExportAt)
        }

    @Test
    fun lastImport_persistsInItsOwnState() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto(sync_state = SyncStateProto(last_transaction_sync_time = 42L)))
            val settings = SettingsDataSource(store)
            settings.setRefreshMinutes(10)
            settings.setLastExportAt(456L)
            val source = ImportDataSource(store)
            assertEquals(LastImportSummary(), source.lastImport.first())
            source.setLastImport(
                LastImportSummary(
                    at = 123_456L,
                    fileName = "trades.csv",
                    imported = 12,
                    skipped = 2,
                ),
            )
            settings.setOpenTime(12, 0)
            val lastImport = ImportDataSource(MemoryDataStore(store.data.first())).lastImport.first()
            assertEquals(10, settings.appSettings.first().refreshMinutes)
            assertEquals(456L, settings.appSettings.first().lastExportAt)
            assertEquals(42L, SyncDataSource(store).lastTransactionSyncTime.first())
            assertEquals(123_456L, lastImport.at)
            assertEquals("trades.csv", lastImport.fileName)
            assertEquals(12, lastImport.imported)
            assertEquals(2, lastImport.skipped)
        }

    @Test
    fun syncTimestamp_tracksUpdatesAndClears() =
        runTest {
            val source = SyncDataSource(MemoryDataStore(GainfulDataProto()))
            assertEquals(0L, source.lastTransactionSyncTime.first())
            source.setLastTransactionSyncTime(42L)
            assertEquals(42L, source.lastTransactionSyncTime.first())
            source.clearSyncState()
            assertEquals(0L, source.lastTransactionSyncTime.first())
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
