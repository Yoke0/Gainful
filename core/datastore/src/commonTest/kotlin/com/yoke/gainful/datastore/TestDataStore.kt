package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class TestDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
    private val state = MutableStateFlow(initial)

    override val data: Flow<GainfulDataProto> = state

    override suspend fun updateData(
        transform: suspend (GainfulDataProto) -> GainfulDataProto,
    ): GainfulDataProto {
        val updated = transform(state.value)
        // Exercise on-disk protobuf encoding rather than only copying in-memory values.
        state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
        return state.value
    }
}
