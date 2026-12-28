package com.yoke.gainful.datastore

import com.yoke.gainful.common.desktopAppDataDirectory
import com.yoke.gainful.common.legacyDesktopDataDirectory
import com.yoke.gainful.common.migrateLegacyFileIfNeeded
import okio.Path
import okio.Path.Companion.toPath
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
