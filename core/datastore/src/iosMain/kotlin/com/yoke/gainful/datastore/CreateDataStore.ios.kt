package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.cinterop.ExperimentalForeignApi
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
private fun documentDir(): String? {
    val documentDirectory =
        NSFileManager.defaultManager.URLForDirectory(
            directory = NSDocumentDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = false,
            error = null,
        )
    return requireNotNull(documentDirectory).path
}

fun getDataStorePath(): () -> okio.Path = {
    (documentDir() + "/$DATASTORE_FILE").toPath()
}

actual fun createGainfulDataStore(produceFile: () -> Path): DataStore<GainfulDataProto> =
    DataStoreFactory.create(
        OkioStorage(
            fileSystem = FileSystem.SYSTEM,
            serializer = GainfulDataSerializer,
            producePath = produceFile,
        ),
    )
