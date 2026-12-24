package com.yoke.gainful.data.account

import androidx.datastore.core.DataStore
import com.yoke.gainful.datastore.AccountDataStoreFactory
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ActiveAccountRepositoriesTest {
    @Test
    fun adaptersFollowTheSessionScope() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val scopeFactory =
                AccountDataScopeFactory(
                    accountDataStoreFactory = AccountDataStoreFactory(store),
                    transactionDao = FakeTransactionDao(),
                    syncQueueDao = FakeSyncQueueDao(),
                    pnlCacheDao = FakePnlCacheDao(),
                    transactionMigrationDao = FakeTransactionMigrationDao(),
                )
            val provider = AccountDataScopeProvider()
            val settings = ActiveAppSettingsRepository(provider)
            val watchlist = ActiveWatchlistRepository(provider)

            provider.set(scopeFactory.create("a"))
            settings.setRefreshMinutes(7)
            watchlist.add("600519")
            assertEquals(7, settings.appSettings.first().refreshMinutes)
            assertEquals(listOf("600519"), watchlist.quoteIds.first())

            provider.set(scopeFactory.create("b"))
            assertEquals(AppSettings(), settings.appSettings.first())
            assertEquals(emptyList(), watchlist.quoteIds.first())

            provider.set(scopeFactory.create("a"))
            assertEquals(7, settings.appSettings.first().refreshMinutes)
            assertEquals(listOf("600519"), watchlist.quoteIds.first())
        }

    @Test
    fun adapterFailsClosedWithoutASession() =
        runTest {
            val settings = ActiveAppSettingsRepository(AccountDataScopeProvider())

            assertEquals(AppSettings(), settings.appSettings.first())
            assertFailsWith<IllegalStateException> {
                settings.setRefreshMinutes(5)
            }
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
