package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.DeviceStateProto
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.first
import kotlin.uuid.Uuid

class DeviceDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    suspend fun getOrCreateInstallationId(): String {
        val existing = dataStore.data.first().device_state?.installation_id.validInstallationId()
        if (existing != null) return existing

        val updated =
            dataStore.updateData { data ->
                val current = data.device_state?.installation_id.validInstallationId()
                if (current != null) {
                    data
                } else {
                    data.copy(
                        device_state =
                            DeviceStateProto(
                                installation_id = Uuid.random().toString(),
                            ),
                    )
                }
            }
        return checkNotNull(updated.device_state?.installation_id.validInstallationId())
    }

    private fun String?.validInstallationId(): String? =
        this?.let { value -> runCatching { Uuid.parse(value).toString() }.getOrNull() }
}
