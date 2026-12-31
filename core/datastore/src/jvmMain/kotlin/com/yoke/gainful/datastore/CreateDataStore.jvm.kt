package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import com.yoke.gainful.common.desktopAppDataDirectory
import com.yoke.gainful.common.legacyDesktopDataDirectory
import com.yoke.gainful.common.migrateLegacyFileIfNeeded
import com.yoke.gainful.proto.GainfulDataProto
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import java.io.File

fun getDataStorePath(): () -> Path =
    getDataStorePath(
        dataDir = desktopAppDataDirectory(),
        legacyDir = legacyDesktopDataDirectory(),
    )

internal fun getDataStorePath(
    dataDir: File,
    legacyDir: File = legacyDesktopDataDirectory(),
): () -> Path {
    migrateLegacyFileIfNeeded(
        legacyDir = legacyDir,
        targetDir = dataDir,
        fileName = DATASTORE_FILE,
    )
    val file = File(dataDir, DATASTORE_FILE)
    return { file.absolutePath.toPath() }
}

actual fun createGainfulDataStore(produceFile: () -> Path): DataStore<GainfulDataProto> =
    DataStoreFactory.create(
        OkioStorage(
            fileSystem = FileSystem.SYSTEM,
            serializer = GainfulDataSerializer,
            producePath = produceFile,
        ),
    )
