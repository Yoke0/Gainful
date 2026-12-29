package com.yoke.gainful.datastore

import com.yoke.gainful.model.WatchlistAddResult
import com.yoke.gainful.model.WatchlistEntry
import com.yoke.gainful.proto.AccountDataProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.WatchlistFollowTimeProto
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

    @Test
    fun addRecordsFollowTimeAndRemoveClearsIt() =
        runTest {
            val source =
                AccountWatchlistDataSource(
                    AccountDataStoreFactory(TestDataStore(GainfulDataProto())).forAccount("a"),
                    now = { 1_234L },
                )

            assertEquals(WatchlistAddResult.Added, source.add("a"))
            assertEquals(listOf(WatchlistEntry("a", 1_234L)), source.entries.first())

            source.remove("a")

            assertEquals(emptyList(), source.entries.first())
        }

    @Test
    fun setOrderKeepsFollowTimes() =
        runTest {
            val source =
                AccountWatchlistDataSource(
                    AccountDataStoreFactory(TestDataStore(GainfulDataProto())).forAccount("a"),
                    now = { 1_000L },
                )
            source.add("a")
            source.add("b")

            source.setOrder(listOf("b", "a"))

            assertEquals(
                listOf(WatchlistEntry("b", 1_000L), WatchlistEntry("a", 1_000L)),
                source.entries.first(),
            )
        }

    @Test
    fun addEnforcesItemLimit() =
        runTest {
            val source =
                AccountWatchlistDataSource(
                    AccountDataStoreFactory(TestDataStore(GainfulDataProto())).forAccount("a"),
                )

            assertEquals(WatchlistAddResult.Added, source.add("a", maxItems = 2))
            assertEquals(WatchlistAddResult.Added, source.add("b", maxItems = 2))
            assertEquals(WatchlistAddResult.LimitReached, source.add("c", maxItems = 2))
            assertEquals(WatchlistAddResult.AlreadyPresent, source.add("a", maxItems = 2))
        }

    @Test
    fun applyServerSnapshotMergesTimesAndUpdatesBase() =
        runTest {
            val store =
                TestDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to
                                    AccountDataProto(
                                        watchlist =
                                            WatchlistProto(
                                                quote_ids = listOf("a"),
                                                followed_at =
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
            val source = AccountWatchlistDataSource(AccountDataStoreFactory(store).forAccount("a"))

            source.applyServerSnapshot(
                serverItems =
                    listOf(
                        WatchlistEntry("a", 200L),
                        WatchlistEntry("b", 300L),
                    ),
                serverVersion = 5L,
                syncedAt = 999L,
            )

            assertEquals(
                listOf(WatchlistEntry("a", 200L), WatchlistEntry("b", 300L)),
                source.entries.first(),
            )
            val state = source.readSyncState()
            assertEquals(listOf("a", "b"), state.baseQuoteIds)
            assertEquals(mapOf("a" to 200L, "b" to 300L), state.baseFollowedAt)
            assertEquals(5L, state.baseVersion)
            assertEquals(999L, state.lastSyncedAt)
            assertEquals(false, state.hasPendingChanges)
        }

    @Test
    fun applyServerSnapshotSkipsUnchangedListButUpdatesTimestamp() =
        runTest {
            val store =
                TestDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to
                                    AccountDataProto(
                                        watchlist =
                                            WatchlistProto(
                                                quote_ids = listOf("a"),
                                                synced_quote_ids = listOf("a"),
                                                synced_version = 5L,
                                                last_synced_at = 100L,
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
                                                            followed_at = 200L,
                                                        ),
                                                    ),
                                            ),
                                    ),
                            ),
                    ),
                )
            val source = AccountWatchlistDataSource(AccountDataStoreFactory(store).forAccount("a"))

            source.applyServerSnapshot(
                serverItems = listOf(WatchlistEntry("a", 200L)),
                serverVersion = 5L,
                syncedAt = 999L,
            )

            val state = source.readSyncState()
            assertEquals(listOf("a"), state.localQuoteIds)
            assertEquals(5L, state.baseVersion)
            assertEquals(999L, state.lastSyncedAt)
        }

    @Test
    fun syncStateDetectsTimeOnlyChange() =
        runTest {
            val store =
                TestDataStore(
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
            val source = AccountWatchlistDataSource(AccountDataStoreFactory(store).forAccount("a"))

            assertEquals(true, source.readSyncState().hasPendingChanges)
        }

    @Test
    fun clearSyncStateKeepsLocalListAndTimes() =
        runTest {
            val store =
                TestDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to
                                    AccountDataProto(
                                        watchlist =
                                            WatchlistProto(
                                                quote_ids = listOf("a"),
                                                synced_quote_ids = listOf("a"),
                                                synced_version = 2L,
                                                last_synced_at = 999L,
                                            ),
                                    ),
                            ),
                    ),
                )
            val source = AccountWatchlistDataSource(AccountDataStoreFactory(store).forAccount("a"))

            source.clearSyncState()

            val state = source.readSyncState()
            assertEquals(listOf("a"), state.localQuoteIds)
            assertEquals(emptyList(), state.baseQuoteIds)
            assertEquals(0L, state.baseVersion)
            assertEquals(0L, state.lastSyncedAt)
        }
}
