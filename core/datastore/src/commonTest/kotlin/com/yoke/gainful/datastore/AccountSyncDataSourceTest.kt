package com.yoke.gainful.datastore

import com.yoke.gainful.proto.AccountDataProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.SyncStateProto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccountSyncDataSourceTest {
    @Test
    fun cursorAndLastSyncAreIsolatedByAccount() =
        runTest {
            val store =
                TestDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to AccountDataProto(sync_state = SyncStateProto(transaction_cursor = "a-cursor")),
                                "b" to AccountDataProto(sync_state = SyncStateProto(transaction_cursor = "b-cursor")),
                            ),
                    ),
                )
            val factory = AccountDataStoreFactory(store)
            val a = AccountSyncDataSource(factory.forAccount("a"))
            val b = AccountSyncDataSource(factory.forAccount("b"))

            a.setTransactionCursor("a-new")
            a.setLastSyncAt(42L)

            assertEquals("a-new", a.getTransactionCursor()?.cursor)
            assertEquals("a", a.getTransactionCursor()?.userId)
            assertEquals("b-cursor", b.getTransactionCursor()?.cursor)
            assertEquals(0L, b.getLastSyncAt())
            assertEquals(42L, a.getLastSyncAt())
        }

    @Test
    fun clearSyncState_doesNotClearOtherAccount() =
        runTest {
            val store =
                TestDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to
                                    AccountDataProto(
                                        sync_state =
                                            SyncStateProto(
                                                transaction_cursor = "a-cursor",
                                                last_sync_at = 42L,
                                            ),
                                    ),
                                "b" to
                                    AccountDataProto(
                                        sync_state =
                                            SyncStateProto(
                                                transaction_cursor = "b-cursor",
                                                last_sync_at = 99L,
                                            ),
                                    ),
                            ),
                    ),
                )
            val factory = AccountDataStoreFactory(store)

            AccountSyncDataSource(factory.forAccount("a")).clearSyncState()

            assertNull(factory.forAccount("a").data.first().sync_state?.transaction_cursor?.ifEmpty { null })
            assertEquals("b-cursor", factory.forAccount("b").data.first().sync_state?.transaction_cursor)
            assertEquals(99L, factory.forAccount("b").data.first().sync_state?.last_sync_at)
        }

    @Test
    fun legacyBoundaryAndCursorOwnerAreAccountScoped() =
        runTest {
            val store =
                TestDataStore(
                    GainfulDataProto(
                        accounts =
                            mapOf(
                                "a" to
                                    AccountDataProto(
                                        sync_state = SyncStateProto(last_transaction_sync_time = 500L),
                                    ),
                                "b" to
                                    AccountDataProto(
                                        sync_state = SyncStateProto(last_transaction_sync_time = 700L),
                                    ),
                            ),
                    ),
                )
            val factory = AccountDataStoreFactory(store)
            val a = AccountSyncDataSource(factory.forAccount("a"))
            val b = AccountSyncDataSource(factory.forAccount("b"))

            assertTrue(a.isAccountActive("a"))
            assertFalse(a.isAccountActive("b"))
            assertEquals(500L, a.getLegacyLastTransactionSyncTime())
            assertEquals(700L, b.getLegacyLastTransactionSyncTime())

            a.clearLegacyLastTransactionSyncTime()
            assertEquals(0L, a.getLegacyLastTransactionSyncTime())
            assertEquals(700L, b.getLegacyLastTransactionSyncTime())

            assertFailsWith<IllegalArgumentException> {
                a.setTransactionCursor(userId = "b", cursor = "wrong-account")
            }
        }
}
