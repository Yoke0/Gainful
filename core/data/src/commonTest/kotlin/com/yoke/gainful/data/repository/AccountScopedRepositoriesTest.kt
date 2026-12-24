package com.yoke.gainful.data.repository

import androidx.datastore.core.DataStore
import com.yoke.gainful.datastore.AccountDataStoreFactory
import com.yoke.gainful.datastore.AccountImportDataSource
import com.yoke.gainful.datastore.AccountSettingsDataSource
import com.yoke.gainful.datastore.AccountWatchlistDataSource
import com.yoke.gainful.model.AccountSettings
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AccountScopedRepositoriesTest {
    @Test
    fun settingsWatchlistAndImportAreIsolatedByAccount() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val dataStoreFactory = AccountDataStoreFactory(store)
            val aData = dataStoreFactory.forAccount("a")
            val bData = dataStoreFactory.forAccount("b")
            val aSettings = OfflineAccountSettingsRepository(AccountSettingsDataSource(aData))
            val bSettings = OfflineAccountSettingsRepository(AccountSettingsDataSource(bData))
            val aWatchlist = OfflineAccountWatchlistRepository(AccountWatchlistDataSource(aData))
            val bWatchlist = OfflineAccountWatchlistRepository(AccountWatchlistDataSource(bData))
            val aImport = OfflineAccountImportRepository(AccountImportDataSource(aData))
            val bImport = OfflineAccountImportRepository(AccountImportDataSource(bData))

            aSettings.setRefreshMinutes(7)
            aWatchlist.add("600519")
            aImport.setLastImport(LastImportSummary(at = 10L, fileName = "a.csv", imported = 2))

            assertEquals(AccountSettings(refreshMinutes = 7), aSettings.settings.first())
            assertEquals(AccountSettings(), bSettings.settings.first())
            assertEquals(listOf("600519"), aWatchlist.quoteIds.first())
            assertEquals(emptyList(), bWatchlist.quoteIds.first())
            assertEquals("a.csv", aImport.lastImport.first().fileName)
            assertEquals(0L, bImport.lastImport.first().at)
        }

    private class MemoryDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(
            transform: suspend (GainfulDataProto) -> GainfulDataProto,
        ): GainfulDataProto {
            val updated = transform(state.value)
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }
}
