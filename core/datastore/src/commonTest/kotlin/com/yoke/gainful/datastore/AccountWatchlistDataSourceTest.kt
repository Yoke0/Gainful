package com.yoke.gainful.datastore

import com.yoke.gainful.proto.AccountDataProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AccountWatchlistDataSourceTest {
    @Test
    fun watchlistIsIsolatedByAccount() =
        runTest {
            val store =
                TestDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to AccountDataProto(watchlist = WatchlistProto(quote_ids = listOf("a1"))),
                                "b" to AccountDataProto(watchlist = WatchlistProto(quote_ids = listOf("b1"))),
                            ),
                    ),
                )
            val factory = AccountDataStoreFactory(store)
            val a = AccountWatchlistDataSource(factory.forAccount("a"))
            val b = AccountWatchlistDataSource(factory.forAccount("b"))

            a.add("a2")
            a.remove("a1")

            assertEquals(listOf("a2"), a.quoteIds.first())
            assertEquals(listOf("b1"), b.quoteIds.first())
        }

    @Test
    fun reorder_keepsEntriesMissingFromDisplayedSubset() =
        runTest {
            val source =
                AccountWatchlistDataSource(
                    AccountDataStoreFactory(TestDataStore(GainfulDataProto())).forAccount("a"),
                )
            source.add("a")
            source.add("hidden")
            source.add("b")
            source.add("new")

            source.setOrder(listOf("b", "a"))

            assertEquals(listOf("b", "a", "hidden", "new"), source.quoteIds.first())
        }

    @Test
    fun clear_doesNotTouchOtherAccount() =
        runTest {
            val store =
                TestDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to AccountDataProto(watchlist = WatchlistProto(quote_ids = listOf("a1"))),
                                "b" to AccountDataProto(watchlist = WatchlistProto(quote_ids = listOf("b1"))),
                            ),
                    ),
                )
            val factory = AccountDataStoreFactory(store)

            AccountWatchlistDataSource(factory.forAccount("a")).clear()

            assertEquals(emptyList(), factory.forAccount("a").data.first().watchlist?.quote_ids)
            assertEquals(listOf("b1"), factory.forAccount("b").data.first().watchlist?.quote_ids)
        }
}
