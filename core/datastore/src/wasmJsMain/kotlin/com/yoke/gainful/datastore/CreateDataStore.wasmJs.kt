package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.WebLocalStorage
import com.yoke.gainful.proto.GainfulDataProto
import okio.Path

actual fun createGainfulDataStore(produceFile: () -> Path): DataStore<GainfulDataProto> =
    DataStoreFactory.create(
        WebLocalStorage(
            serializer = GainfulDataSerializer,
            name = DATASTORE_FILE,
        ),
    )
