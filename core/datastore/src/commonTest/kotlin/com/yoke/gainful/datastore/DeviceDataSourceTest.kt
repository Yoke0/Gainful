package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.DeviceStateProto
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class DeviceDataSourceTest {
    @Test
    fun `first call generates and persists an installation id`() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val source = DeviceDataSource(store)

            val first = source.getOrCreateInstallationId()
            val second = source.getOrCreateInstallationId()

            assertEquals(first, second)
            assertTrue(runCatching { Uuid.parse(first) }.isSuccess)
            assertEquals(first, store.data.first().device_state?.installation_id)
        }

    @Test
    fun `existing installation id is reused`() =
        runTest {
            val existing = Uuid.random().toString()
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        device_state = DeviceStateProto(installation_id = existing),
                    ),
                )

            assertEquals(existing, DeviceDataSource(store).getOrCreateInstallationId())
        }

    @Test
    fun `invalid stored installation id is replaced`() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        device_state = DeviceStateProto(installation_id = "not-a-uuid"),
                    ),
                )

            val generated = DeviceDataSource(store).getOrCreateInstallationId()

            assertTrue(generated != "not-a-uuid")
            assertTrue(runCatching { Uuid.parse(generated) }.isSuccess)
        }

    @Test
    fun `concurrent calls return the same installation id`() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val source = DeviceDataSource(store)

            val ids =
                List(2) {
                    async { source.getOrCreateInstallationId() }
                }.map { it.await() }

            assertEquals(1, ids.distinct().size)
        }

    private class MemoryDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        private val mutex = Mutex()
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto =
            mutex.withLock {
                val updated = transform(state.value)
                state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
                state.value
            }
    }
}
