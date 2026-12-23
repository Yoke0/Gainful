package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.SyncStateProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class WatchlistDataSourceTest {
    @Test
    fun reorder_keepsEntriesMissingFromDisplayedSubset() =
        runTest {
            val source = source("a", "hidden", "b", "new")

            source.setOrder(listOf("b", "a"))

            assertEquals(listOf("b", "a", "hidden", "new"), source.quoteIds.first())
        }

    @Test
    fun reorder_doesNotRestoreRemovedEntriesOrDuplicateIds() =
        runTest {
            val source = source("a", "b")
            source.remove("a")

            source.setOrder(listOf("a", "b", "b", "unknown"))

            assertEquals(listOf("b"), source.quoteIds.first())
        }

    @Test
    fun reorder_emptySnapshotDoesNotClearWatchlist() =
        runTest {
            val source = source("a", "b")

            source.setOrder(emptyList())

            assertEquals(listOf("a", "b"), source.quoteIds.first())
        }

    @Test
    fun reorder_doesNotCreateMembershipInMissingWatchlist() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val source = WatchlistDataSource(store)

            source.setOrder(listOf("a"))

            assertEquals(null, store.data.first().watchlist)
        }

    @Test
    fun clear_removesAllEntriesAndPreservesOtherState() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        watchlist = WatchlistProto(quote_ids = listOf("a", "b")),
                        sync_state = SyncStateProto(last_transaction_sync_time = 42L),
                    ),
                )
            val source = WatchlistDataSource(store)

            source.clear()

            assertEquals(emptyList(), source.quoteIds.first())
            assertEquals(42L, SyncDataSource(store).lastTransactionSyncTime.first())
            source.add("c")
            assertEquals(listOf("c"), source.quoteIds.first())
        }

    @Test
    fun clear_onMissingWatchlist_keepsEmptyState() =
        runTest {
            val source = WatchlistDataSource(MemoryDataStore(GainfulDataProto()))

            source.clear()

            assertEquals(emptyList(), source.quoteIds.first())
        }

    @Test
    fun addAndRemove_preserveOrderAndRejectBlankOrDuplicateIds() =
        runTest {
            val source = source("a")

            source.add(" ")
            source.add("a")
            source.add("b")
            source.remove("unknown")

            assertEquals(listOf("a", "b"), source.quoteIds.first())
            source.remove("a")
            assertEquals(listOf("b"), source.quoteIds.first())
        }

    private fun source(vararg ids: String): WatchlistDataSource =
        WatchlistDataSource(MemoryDataStore(GainfulDataProto(watchlist = WatchlistProto(quote_ids = ids.toList()))))

    private class MemoryDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }
}
