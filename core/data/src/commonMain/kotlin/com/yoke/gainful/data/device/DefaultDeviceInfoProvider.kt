package com.yoke.gainful.data.device

import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.datastore.DeviceDataSource
import com.yoke.gainful.network.device.PlatformDeviceInfoProvider
import kotlinx.coroutines.CancellationException

internal class DefaultDeviceInfoProvider(
    private val platformDeviceInfoProvider: PlatformDeviceInfoProvider,
    private val deviceDataSource: DeviceDataSource,
) : DeviceInfoProvider {
    override suspend fun current(): DeviceInfo {
        val platform =
            try {
                platformDeviceInfoProvider.current()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                DeviceInfo()
            }
        val installationId =
            try {
                deviceDataSource.getOrCreateInstallationId()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        return platform.copy(installationId = installationId)
    }
}
