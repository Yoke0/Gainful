package com.yoke.gainful.database

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.yoke.gainful.common.desktopAppDataDirectory
import com.yoke.gainful.common.legacyDesktopDataDirectory
import com.yoke.gainful.common.migrateLegacyFileIfNeeded
import java.io.File

private val DATABASE_SIDECAR_SUFFIXES = listOf("-wal", "-shm", "-journal")

fun getDatabaseBuilder(): RoomDatabase.Builder<GainfulDatabase> =
    getDatabaseBuilder(
        dataDir = desktopAppDataDirectory(),
        legacyDir = legacyDesktopDataDirectory(),
    )

internal fun getDatabaseBuilder(
    dataDir: File,
    legacyDir: File = legacyDesktopDataDirectory(),
): RoomDatabase.Builder<GainfulDatabase> {
    migrateLegacyFileIfNeeded(
        legacyDir = legacyDir,
        targetDir = dataDir,
        fileName = DATABASE_NAME,
        sidecarSuffixes = DATABASE_SIDECAR_SUFFIXES,
    )
    val dbFile = File(dataDir, DATABASE_NAME)
    return Room.databaseBuilder<GainfulDatabase>(
        name = dbFile.absolutePath,
    )
}
