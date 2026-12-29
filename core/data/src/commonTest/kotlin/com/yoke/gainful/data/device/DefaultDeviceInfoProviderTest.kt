package com.yoke.gainful.data.device

import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.data.repository.InMemoryDataStore
import com.yoke.gainful.datastore.DeviceDataSource
import com.yoke.gainful.network.device.PlatformDeviceInfoProvider
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DefaultDeviceInfoProviderTest {
    @Test
    fun `combines platform metadata with installation id`() =
        runTest {
            val platform =
                DeviceInfo(
                    platform = "android",
                    model = "Google Pixel 8",
                    osVersion = "15",
                    appVersion = "1.3.5",
                )
            val provider =
                DefaultDeviceInfoProvider(
                    platformDeviceInfoProvider = FakePlatformDeviceInfoProvider(platform),
                    deviceDataSource = DeviceDataSource(InMemoryDataStore(GainfulDataProto())),
                )

            val device = provider.current()

            assertEquals(platform.copy(installationId = device.installationId), device)
            assertNotNull(device.installationId)
        }

    @Test
    fun `platform failure still returns installation id`() =
        runTest {
            val provider =
                DefaultDeviceInfoProvider(
                    platformDeviceInfoProvider =
                        FakePlatformDeviceInfoProvider(
                            failure = IllegalStateException("platform unavailable"),
                        ),
                    deviceDataSource = DeviceDataSource(InMemoryDataStore(GainfulDataProto())),
                )

            val device = provider.current()

            assertNull(device.platform)
            assertNull(device.model)
            assertNotNull(device.installationId)
        }

    @Test
    fun `datastore failure falls back to platform metadata`() =
        runTest {
            val platform = DeviceInfo(platform = "ios", model = "iPhone", osVersion = "18.1")
            val store =
                InMemoryDataStore(GainfulDataProto()).apply {
                    failUpdateWhen = { true }
                }
            val provider =
                DefaultDeviceInfoProvider(
                    platformDeviceInfoProvider = FakePlatformDeviceInfoProvider(platform),
                    deviceDataSource = DeviceDataSource(store),
                )

            val device = provider.current()

            assertEquals(platform, device)
            assertNull(device.installationId)
        }

    private class FakePlatformDeviceInfoProvider(
        private val result: DeviceInfo = DeviceInfo(),
        private val failure: Throwable? = null,
    ) : PlatformDeviceInfoProvider {
        override fun current(): DeviceInfo {
            failure?.let { throw it }
            return result
        }
    }
}
