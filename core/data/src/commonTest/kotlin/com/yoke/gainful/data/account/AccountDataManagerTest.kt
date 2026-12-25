package com.yoke.gainful.data.account

import androidx.datastore.core.DataStore
import com.yoke.gainful.datastore.AccountDataStoreFactory
import com.yoke.gainful.proto.AccountDataProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.WatchlistFollowTimeProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertTrue

class AccountDataManagerTest {
    @Test
    fun snapshotReportsPendingWatchlistChanges() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to
                                    AccountDataProto(
                                        watchlist =
                                            WatchlistProto(
                                                quote_ids = listOf("a"),
                                                synced_quote_ids = listOf("a"),
                                                synced_version = 1L,
                                                followed_at =
                                                    listOf(
                                                        WatchlistFollowTimeProto(
                                                            quote_id = "a",
                                                            followed_at = 200L,
                                                        ),
                                                    ),
                                                synced_followed_at =
                                                    listOf(
                                                        WatchlistFollowTimeProto(
                                                            quote_id = "a",
                                                            followed_at = 100L,
                                                        ),
                                                    ),
                                            ),
                                    ),
                            ),
                    ),
                )
            val scope = scope(store)

            val snapshot = scope.dataManager.snapshot()

            assertTrue(snapshot.hasWatchlist)
            assertTrue(snapshot.hasPendingWatchlistChanges)
        }

    @Test
    fun snapshotReportsCleanWatchlist() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to
                                    AccountDataProto(
                                        watchlist =
                                            WatchlistProto(
                                                quote_ids = listOf("a"),
                                                synced_quote_ids = listOf("a"),
                                                synced_version = 1L,
                                                followed_at =
                                                    listOf(
                                                        WatchlistFollowTimeProto(
                                                            quote_id = "a",
                                                            followed_at = 100L,
                                                        ),
                                                    ),
                                                synced_followed_at =
                                                    listOf(
                                                        WatchlistFollowTimeProto(
                                                            quote_id = "a",
                                                            followed_at = 100L,
                                                        ),
                                                    ),
                                            ),
                                    ),
                            ),
                    ),
                )
            val scope = scope(store)

            val snapshot = scope.dataManager.snapshot()

            assertTrue(snapshot.hasWatchlist)
            assertTrue(!snapshot.hasPendingWatchlistChanges)
        }

    private fun scope(store: MemoryDataStore): AccountDataScope =
        AccountDataScopeFactory(
            accountDataStoreFactory = AccountDataStoreFactory(store),
            transactionDao = FakeTransactionDao(),
            syncQueueDao = FakeSyncQueueDao(),
            pnlCacheDao = FakePnlCacheDao(),
            transactionMigrationDao = FakeTransactionMigrationDao(),
        ).create("a")

    private class MemoryDataStore(
        initial: GainfulDataProto,
    ) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto {
            val updated = transform(state.value)
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }
}
