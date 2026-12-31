package com.yoke.gainful.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import com.yoke.gainful.proto.GainfulDataProto
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM

fun getDataStorePath(context: Context): () -> okio.Path = {
    context.filesDir.resolve(DATASTORE_FILE).absolutePath.toPath()
}

actual fun createGainfulDataStore(produceFile: () -> Path): DataStore<GainfulDataProto> =
    DataStoreFactory.create(
        OkioStorage(
            fileSystem = FileSystem.SYSTEM,
            serializer = GainfulDataSerializer,
            producePath = produceFile,
        ),
    )
