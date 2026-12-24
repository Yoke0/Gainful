package com.yoke.gainful.datastore

import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ActiveSessionDataSourceTest {
    @Test
    fun missingMarkerReadsAsNull() =
        runTest {
            val source = ActiveSessionDataSource(TestDataStore(GainfulDataProto()))

            assertNull(source.activeSession.first())
            assertNull(source.getActiveSession())
        }

    @Test
    fun setAndClearMarkerRoundTrips() =
        runTest {
            val store = TestDataStore(GainfulDataProto())
            val source = ActiveSessionDataSource(store)

            source.setActive("user-1", now = 42L)

            assertEquals("user-1", source.getActiveSession()?.accountId)
            assertEquals(42L, source.getActiveSession()?.verifiedAt)
            assertEquals("user-1", ActiveSessionDataSource(TestDataStore(store.data.first())).getActiveSession()?.accountId)

            source.clear()
            assertNull(source.getActiveSession())
        }
}
