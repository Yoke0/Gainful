package com.yoke.gainful.datastore

import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LegacyAccountMigrationDataSourceTest {
    @Test
    fun missingMarkerIsUninitialized() =
        runTest {
            val source = LegacyAccountMigrationDataSource(TestDataStore(GainfulDataProto()))

            assertEquals(LegacyAccountMigrationStatus.UNINITIALIZED, source.state.first().status)
            assertNull(source.state.first().ownerAccountId)
        }

    @Test
    fun marksCompleted() =
        runTest {
            val source = LegacyAccountMigrationDataSource(TestDataStore(GainfulDataProto()))

            source.markCompleted("user-1", now = 42L)
            val completed = source.getState()
            assertEquals(LegacyAccountMigrationStatus.COMPLETED, completed.status)
            assertEquals("user-1", completed.ownerAccountId)
            assertEquals(42L, completed.completedAt)

            source.clear()
            assertEquals(LegacyAccountMigrationStatus.UNINITIALIZED, source.getState().status)
        }
}
