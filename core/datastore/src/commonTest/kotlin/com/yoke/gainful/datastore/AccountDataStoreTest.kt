package com.yoke.gainful.datastore

import com.yoke.gainful.proto.AccountDataProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.LocalAccountProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccountDataStoreTest {
    @Test
    fun update_onlyChangesTheRequestedAccount() =
        runTest {
            val store =
                TestDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to AccountDataProto(watchlist = WatchlistProto(quote_ids = listOf("a1"))),
                                "b" to AccountDataProto(watchlist = WatchlistProto(quote_ids = listOf("b1"))),
                            ),
                        local_accounts =
                            mapOf(
                                "a" to LocalAccountProto(username = "alice"),
                                "b" to LocalAccountProto(username = "bob"),
                            ),
                    ),
                )
            val factory = AccountDataStoreFactory(store)

            factory.forAccount("a").update { data ->
                data.copy(watchlist = WatchlistProto(quote_ids = listOf("a1", "a2")))
            }

            assertEquals(listOf("a1", "a2"), factory.forAccount("a").data.first().watchlist?.quote_ids)
            assertEquals(listOf("b1"), factory.forAccount("b").data.first().watchlist?.quote_ids)
            assertEquals(setOf("a", "b"), store.data.first().local_accounts.keys)
        }

    @Test
    fun missingAccount_readsEmptyWithoutCreatingAnEntry() =
        runTest {
            val store = TestDataStore(GainfulDataProto())
            val account = AccountDataStoreFactory(store).forAccount("a")

            assertEquals(AccountDataProto(), account.data.first())
            assertTrue(store.data.first().accounts.isEmpty())
        }

    @Test
    fun accountIdIsAvailableToSources() =
        runTest {
            val account = AccountDataStoreFactory(TestDataStore(GainfulDataProto())).forAccount("user-1")

            assertEquals("user-1", account.accountId)
        }

    @Test
    fun remove_onlyRemovesTheRequestedAccountEntry() =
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

            factory.forAccount("a").remove()

            assertNull(store.data.first().accounts["a"])
            assertEquals(listOf("b1"), factory.forAccount("b").data.first().watchlist?.quote_ids)
        }
}
