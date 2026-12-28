package com.yoke.gainful.common

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val APP_DATA_DIRECTORY_NAME = "Gainful"
private const val LINUX_APP_DATA_DIRECTORY_NAME = "gainful"
private const val MIGRATION_MARKER_SUFFIX = ".migrating"
private const val MIGRATION_TEMP_SUFFIX = ".migrating.tmp"
private const val MIGRATED_SUFFIX = ".migrated"
private const val TAG = "DesktopAppData"

fun desktopAppDataDirectory(): File =
    resolveDesktopAppDataDirectory(
        os = DesktopOs.current(),
        userHome = System.getProperty("user.home").orEmpty(),
        env = { name -> System.getenv(name) },
    )

fun legacyDesktopDataDirectory(): File =
    File(System.getProperty("java.io.tmpdir") ?: System.getProperty("user.home").orEmpty())

internal fun resolveDesktopAppDataDirectory(
    os: DesktopOs,
    userHome: String,
    env: (String) -> String?,
): File {
    require(userHome.isNotBlank()) { "user.home must be set" }
    val home = File(userHome)
    val directory =
        when {
            os.isMacOs -> {
                File(home, "Library/Application Support/$APP_DATA_DIRECTORY_NAME")
            }

            os.isWindows -> {
                val localAppData = env("LOCALAPPDATA").orEmpty()
                val base =
                    if (localAppData.isNotBlank()) {
                        File(localAppData)
                    } else {
                        File(home, "AppData/Local")
                    }
                File(base, APP_DATA_DIRECTORY_NAME)
            }

            else -> {
                val xdgDataHome = env("XDG_DATA_HOME").orEmpty()
                val base =
                    if (xdgDataHome.isNotBlank() && File(xdgDataHome).isAbsolute) {
                        File(xdgDataHome)
                    } else {
                        File(home, ".local/share")
                    }
                File(base, LINUX_APP_DATA_DIRECTORY_NAME)
            }
        }
    ensureDirectory(directory)
    return directory
}

/**
 * Moves a legacy data file into the durable application data directory. Only the first run
 * without a target file migrates. Partial copies are cleaned up on the next attempt and the
 * legacy files are kept until a complete copy succeeds.
 */
fun migrateLegacyFileIfNeeded(
    legacyDir: File,
    targetDir: File,
    fileName: String,
    sidecarSuffixes: List<String> = emptyList(),
): Boolean {
    val targetMain = File(targetDir, fileName)
    val legacyMain = File(legacyDir, fileName)
    val marker = File(targetDir, ".$fileName$MIGRATION_MARKER_SUFFIX")

    if (marker.exists()) {
        if (targetMain.exists() && !legacyMain.exists()) {
            marker.delete()
            return false
        }
        deleteTargetFiles(targetDir, fileName, sidecarSuffixes)
        if (!marker.delete()) {
            Logger.error(TAG, "Unable to remove migration marker ${marker.absolutePath}")
            return false
        }
    }
    if (targetMain.exists() || !legacyMain.exists()) return false

    if (!targetDir.isDirectory && !targetDir.mkdirs()) {
        Logger.error(TAG, "Unable to create desktop data directory ${targetDir.absolutePath}")
        return false
    }
    deleteTargetFiles(targetDir, fileName, sidecarSuffixes)
    if (!marker.createNewFile()) {
        Logger.error(TAG, "Unable to create migration marker ${marker.absolutePath}")
        return false
    }

    val suffixes = listOf("") + sidecarSuffixes
    val staged = mutableListOf<Pair<File, File>>()
    try {
        for (suffix in suffixes) {
            val source = File(legacyDir, fileName + suffix)
            if (!source.exists()) continue
            val temp = File(targetDir, ".$fileName$MIGRATION_TEMP_SUFFIX$suffix")
            Files.copy(source.toPath(), temp.toPath(), StandardCopyOption.REPLACE_EXISTING)
            staged += temp to File(targetDir, fileName + suffix)
        }
        for ((temp, target) in staged) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } catch (e: Exception) {
        Logger.error(
            TAG,
            "Failed to migrate $fileName from ${legacyDir.absolutePath} to ${targetDir.absolutePath}",
            e,
        )
        staged.forEach { (temp, _) -> temp.delete() }
        deleteTargetFiles(targetDir, fileName, sidecarSuffixes)
        marker.delete()
        return false
    }

    if (!marker.delete()) {
        Logger.warn(TAG, "Migrated $fileName but could not remove marker ${marker.absolutePath}")
    }
    renameLegacyFiles(legacyDir, fileName, suffixes)
    Logger.info(TAG, "Migrated legacy desktop data $fileName to ${targetDir.absolutePath}")
    return true
}

private fun deleteTargetFiles(
    targetDir: File,
    fileName: String,
    sidecarSuffixes: List<String>,
) {
    val suffixes = listOf("") + sidecarSuffixes
    for (suffix in suffixes) {
        File(targetDir, fileName + suffix).delete()
        File(targetDir, ".$fileName$MIGRATION_TEMP_SUFFIX$suffix").delete()
    }
}

private fun renameLegacyFiles(
    legacyDir: File,
    fileName: String,
    suffixes: List<String>,
) {
    for (suffix in suffixes) {
        val source = File(legacyDir, fileName + suffix)
        if (!source.exists()) continue
        val target = File(legacyDir, fileName + suffix + MIGRATED_SUFFIX)
        runCatching {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }.onFailure {
            Logger.warn(TAG, "Unable to rename legacy desktop data ${source.absolutePath}")
        }
    }
}

private fun ensureDirectory(directory: File) {
    if (directory.isDirectory) return
    if (directory.exists()) {
        error("Desktop data path ${directory.absolutePath} exists but is not a directory")
    }
    if (!directory.mkdirs()) {
        error("Unable to create desktop data directory ${directory.absolutePath}")
    }
}
