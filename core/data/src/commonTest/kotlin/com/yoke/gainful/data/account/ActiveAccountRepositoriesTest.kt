package com.yoke.gainful.data.account

import androidx.datastore.core.DataStore
import com.yoke.gainful.datastore.AccountDataStoreFactory
import com.yoke.gainful.datastore.StoredTransactionCursor
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.SyncStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
            settings.setLastQuoteRefreshAt(123L)
            watchlist.add("600519")
            assertEquals(7, settings.appSettings.first().refreshMinutes)
            assertEquals(123L, settings.appSettings.first().lastQuoteRefreshAt)
            assertEquals(listOf("600519"), watchlist.quoteIds.first())

            provider.set(scopeFactory.create("b"))
            assertEquals(AppSettings(), settings.appSettings.first())
            assertEquals(emptyList(), watchlist.quoteIds.first())

            provider.set(scopeFactory.create("a"))
            assertEquals(7, settings.appSettings.first().refreshMinutes)
            assertEquals(123L, settings.appSettings.first().lastQuoteRefreshAt)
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

    @Test
    fun transactionSyncCursorFollowsTheSessionAccountAndKeepsLegacyBoundarySeparate() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val legacy = SyncDataSource(store)
            val scopeFactory =
                AccountDataScopeFactory(
                    accountDataStoreFactory = AccountDataStoreFactory(store),
                    transactionDao = FakeTransactionDao(),
                    syncQueueDao = FakeSyncQueueDao(),
                    pnlCacheDao = FakePnlCacheDao(),
                    transactionMigrationDao = FakeTransactionMigrationDao(),
                )
            val provider = AccountDataScopeProvider()
            val sync = ActiveTransactionSyncDataSource(provider)

            assertFalse(sync.isAccountActive("a"))
            provider.set(scopeFactory.create("a"))
            assertTrue(sync.isAccountActive("a"))
            assertFalse(sync.isAccountActive("b"))
            sync.setTransactionCursor(userId = "a", cursor = "cursor-a")
            sync.setLastSyncAt(123L)
            assertEquals(StoredTransactionCursor(cursor = "cursor-a", userId = "a"), sync.getTransactionCursor())
            assertEquals(123L, sync.getLastSyncAt())
            assertNull(legacy.getTransactionCursor())
            assertFailsWith<IllegalArgumentException> {
                sync.setTransactionCursor(userId = "b", cursor = "wrong-account")
            }

            provider.set(scopeFactory.create("b"))
            assertTrue(sync.isAccountActive("b"))
            assertFalse(sync.isAccountActive("a"))
            assertNull(sync.getTransactionCursor())
            assertEquals(0L, sync.getLastSyncAt())

            provider.set(scopeFactory.create("a"))
            AccountDataStoreFactory(store).forAccount("a").update { data ->
                data.copy(
                    sync_state =
                        (data.sync_state ?: SyncStateProto()).copy(
                            last_transaction_sync_time = 88L,
                        ),
                )
            }
            store.updateData { data ->
                data.copy(
                    sync_state =
                        (data.sync_state ?: SyncStateProto()).copy(
                            last_transaction_sync_time = 77L,
                        ),
                )
            }
            assertTrue(scopeFactory.create("a").dataManager.snapshot().hasSyncCursor)
            assertEquals(88L, sync.getLegacyLastTransactionSyncTime())
            sync.clearLegacyLastTransactionSyncTime()
            assertEquals(0L, sync.getLegacyLastTransactionSyncTime())
            assertEquals(77L, legacy.getLegacyLastTransactionSyncTime())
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
