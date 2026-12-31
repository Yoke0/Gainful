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
import kotlin.test.assertNull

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
            val store = MemoryDataStore(GainfulDataProto(sync_state = SyncStateProto(last_sync_at = 42L)))
            val source = SettingsDataSource(store)
            source.setOpenTime(12, 0)
            source.setGainLossColorScheme(GainLossColorScheme.GREEN_UP)
            source.setLastExportAt(123_456L)
            assertEquals(123_456L, source.appSettings.first().lastExportAt)
            assertEquals(0, source.appSettings.first().openMinute)
            assertEquals(GainLossColorScheme.GREEN_UP, source.appSettings.first().gainLossColorScheme)
            assertEquals(42L, SyncDataSource(store).lastSyncAt.first())
            source.setRefreshMinutes(10)
            assertEquals(123_456L, SettingsDataSource(store).appSettings.first().lastExportAt)
        }

    @Test
    fun quoteRefreshTimestamp_persistsAndRoundTrips() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val source = SettingsDataSource(store)
            source.setLastQuoteRefreshAt(654_321L)

            assertEquals(654_321L, source.appSettings.first().lastQuoteRefreshAt)
            assertEquals(654_321L, SettingsDataSource(MemoryDataStore(store.data.first())).appSettings.first().lastQuoteRefreshAt)

            source.setLastExportAt(123L)
            assertEquals(654_321L, source.appSettings.first().lastQuoteRefreshAt)
        }

    @Test
    fun lastImport_persistsInItsOwnState() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto(sync_state = SyncStateProto(last_sync_at = 42L)))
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
            assertEquals(42L, SyncDataSource(store).lastSyncAt.first())
            assertEquals(123_456L, lastImport.at)
            assertEquals("trades.csv", lastImport.fileName)
            assertEquals(12, lastImport.imported)
            assertEquals(2, lastImport.skipped)
        }

    @Test
    fun syncTimestamp_tracksUpdatesAndClears() =
        runTest {
            val source = SyncDataSource(MemoryDataStore(GainfulDataProto()))
            assertEquals(0L, source.lastSyncAt.first())
            source.setLastSyncAt(42L)
            assertEquals(42L, source.lastSyncAt.first())
            source.clearSyncState()
            assertEquals(0L, source.lastSyncAt.first())
        }

    @Test
    fun transactionCursor_storesCursorAndOwnerTogetherAndClears() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val source = SyncDataSource(store)

            assertNull(source.getTransactionCursor())
            source.setTransactionCursor(userId = "user-1", cursor = "cursor-1")
            // Cursor and owner are persisted by a single DataStore update so they cannot diverge.
            assertEquals(1, store.updateCalls)
            assertEquals(StoredTransactionCursor("cursor-1", "user-1"), source.getTransactionCursor())
            assertEquals(StoredTransactionCursor("cursor-1", "user-1"), source.transactionCursor.first())

            source.setTransactionCursor(userId = "user-2", cursor = "cursor-2")
            assertEquals(2, store.updateCalls)
            assertEquals(StoredTransactionCursor("cursor-2", "user-2"), source.getTransactionCursor())

            // Survives a protobuf round-trip and keeps unrelated state intact.
            val reloaded = SyncDataSource(MemoryDataStore(store.data.first()))
            assertEquals(StoredTransactionCursor("cursor-2", "user-2"), reloaded.getTransactionCursor())

            source.clearTransactionCursor()
            assertNull(source.getTransactionCursor())
        }

    @Test
    fun transactionCursor_surfacesHalfWrittenPairsAsInvalidInsteadOfDroppingThem() =
        runTest {
            val cursorOnly =
                SyncDataSource(
                    MemoryDataStore(
                        GainfulDataProto(
                            sync_state = SyncStateProto(transaction_cursor = "cursor-1"),
                        ),
                    ),
                )
            val ownerOnly =
                SyncDataSource(
                    MemoryDataStore(
                        GainfulDataProto(
                            sync_state = SyncStateProto(transaction_cursor_user_id = "user-1"),
                        ),
                    ),
                )

            assertEquals(StoredTransactionCursor("cursor-1", ""), cursorOnly.getTransactionCursor())
            assertEquals(StoredTransactionCursor("", "user-1"), ownerOnly.getTransactionCursor())
        }

    @Test
    fun legacySyncBoundary_isReadAndClearedIndependentlyOfCursor() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        sync_state =
                            SyncStateProto(
                                last_transaction_sync_time = 99L,
                                transaction_cursor = "cursor-1",
                                transaction_cursor_user_id = "user-1",
                                last_sync_at = 42L,
                            ),
                    ),
                )
            val source = SyncDataSource(store)

            assertEquals(99L, source.getLegacyLastTransactionSyncTime())
            source.clearLegacyLastTransactionSyncTime()
            assertEquals(0L, source.getLegacyLastTransactionSyncTime())
            assertEquals(StoredTransactionCursor("cursor-1", "user-1"), source.getTransactionCursor())
            assertEquals(42L, source.getLastSyncAt())

            source.clearSyncState()
            assertEquals(0L, source.getLegacyLastTransactionSyncTime())
            assertNull(source.getTransactionCursor())
            assertEquals(0L, source.getLastSyncAt())
        }

    @Test
    fun clearSyncState_preservesUnrelatedState() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        app_settings = AppSettingsProto(refresh_minutes = 10),
                        sync_state =
                            SyncStateProto(
                                last_transaction_sync_time = 99L,
                                transaction_cursor = "cursor-1",
                                transaction_cursor_user_id = "user-1",
                                last_sync_at = 42L,
                            ),
                    ),
                )
            SyncDataSource(store).clearSyncState()

            assertEquals(10, SettingsDataSource(store).appSettings.first().refreshMinutes)
            assertNull(SyncDataSource(store).getTransactionCursor())
        }

    private class MemoryDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        var updateCalls = 0
            private set
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto {
            updateCalls++
            val updated = transform(state.value)
            // Exercise on-disk protobuf encoding rather than only copying in-memory values.
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }
}
