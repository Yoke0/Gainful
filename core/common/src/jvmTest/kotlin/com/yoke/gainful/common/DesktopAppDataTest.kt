package com.yoke.gainful.common

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopAppDataTest {
    @Test
    fun macOsUsesApplicationSupport() {
        withTempDir { home ->
            val directory =
                resolveDesktopAppDataDirectory(
                    os = DesktopOs.MACOS,
                    userHome = home.absolutePath,
                    env = { null },
                )

            assertEquals(File(home, "Library/Application Support/Gainful"), directory)
            assertTrue(directory.isDirectory)
        }
    }

    @Test
    fun windowsUsesLocalAppData() {
        withTempDir { home ->
            withTempDir { localAppData ->
                val directory =
                    resolveDesktopAppDataDirectory(
                        os = DesktopOs.WINDOWS,
                        userHome = home.absolutePath,
                        env = { name -> if (name == "LOCALAPPDATA") localAppData.absolutePath else null },
                    )

                assertEquals(File(localAppData, "Gainful"), directory)
                assertTrue(directory.isDirectory)
            }
        }
    }

    @Test
    fun windowsFallsBackToUserHome() {
        withTempDir { home ->
            val directory =
                resolveDesktopAppDataDirectory(
                    os = DesktopOs.WINDOWS,
                    userHome = home.absolutePath,
                    env = { null },
                )

            assertEquals(File(home, "AppData/Local/Gainful"), directory)
            assertTrue(directory.isDirectory)
        }
    }

    @Test
    fun linuxUsesAbsoluteXdgDataHome() {
        withTempDir { home ->
            withTempDir { xdgDataHome ->
                val directory =
                    resolveDesktopAppDataDirectory(
                        os = DesktopOs.LINUX,
                        userHome = home.absolutePath,
                        env = { name -> if (name == "XDG_DATA_HOME") xdgDataHome.absolutePath else null },
                    )

                assertEquals(File(xdgDataHome, "gainful"), directory)
                assertTrue(directory.isDirectory)
            }
        }
    }

    @Test
    fun linuxIgnoresRelativeXdgDataHome() {
        withTempDir { home ->
            val directory =
                resolveDesktopAppDataDirectory(
                    os = DesktopOs.LINUX,
                    userHome = home.absolutePath,
                    env = { name -> if (name == "XDG_DATA_HOME") "relative/path" else null },
                )

            assertEquals(File(home, ".local/share/gainful"), directory)
            assertTrue(directory.isDirectory)
        }
    }

    @Test
    fun migratesMainAndSidecarsAndMarksLegacyFiles() {
        withTempDir { root ->
            val legacyDir = File(root, "legacy").apply { mkdirs() }
            val targetDir = File(root, "target").apply { mkdirs() }
            File(legacyDir, "gainful.db").writeText("db")
            File(legacyDir, "gainful.db-wal").writeText("wal")
            File(legacyDir, "gainful.db-shm").writeText("shm")

            val migrated =
                migrateLegacyFileIfNeeded(
                    legacyDir = legacyDir,
                    targetDir = targetDir,
                    fileName = "gainful.db",
                    sidecarSuffixes = listOf("-wal", "-shm"),
                )

            assertTrue(migrated)
            assertEquals("db", File(targetDir, "gainful.db").readText())
            assertEquals("wal", File(targetDir, "gainful.db-wal").readText())
            assertEquals("shm", File(targetDir, "gainful.db-shm").readText())
            assertFalse(File(legacyDir, "gainful.db").exists())
            assertFalse(File(legacyDir, "gainful.db-wal").exists())
            assertFalse(File(legacyDir, "gainful.db-shm").exists())
            assertTrue(File(legacyDir, "gainful.db.migrated").exists())
            assertFalse(File(targetDir, ".gainful.db.migrating").exists())
        }
    }

    @Test
    fun doesNotOverwriteExistingTarget() {
        withTempDir { root ->
            val legacyDir = File(root, "legacy").apply { mkdirs() }
            val targetDir = File(root, "target").apply { mkdirs() }
            File(legacyDir, "gainful.datastore_pb").writeText("old")
            File(targetDir, "gainful.datastore_pb").writeText("new")

            val migrated =
                migrateLegacyFileIfNeeded(
                    legacyDir = legacyDir,
                    targetDir = targetDir,
                    fileName = "gainful.datastore_pb",
                )

            assertFalse(migrated)
            assertEquals("new", File(targetDir, "gainful.datastore_pb").readText())
            assertEquals("old", File(legacyDir, "gainful.datastore_pb").readText())
        }
    }

    @Test
    fun cleansPartialTargetAndRetries() {
        withTempDir { root ->
            val legacyDir = File(root, "legacy").apply { mkdirs() }
            val targetDir = File(root, "target").apply { mkdirs() }
            File(legacyDir, "gainful.db").writeText("legacy")
            File(targetDir, "gainful.db").writeText("partial")
            File(targetDir, "gainful.db-wal").writeText("partial-wal")
            File(targetDir, ".gainful.db.migrating").writeText("")

            val migrated =
                migrateLegacyFileIfNeeded(
                    legacyDir = legacyDir,
                    targetDir = targetDir,
                    fileName = "gainful.db",
                    sidecarSuffixes = listOf("-wal"),
                )

            assertTrue(migrated)
            assertEquals("legacy", File(targetDir, "gainful.db").readText())
            assertFalse(File(targetDir, "gainful.db-wal").exists())
            assertFalse(File(targetDir, ".gainful.db.migrating").exists())
        }
    }

    @Test
    fun removesMarkerWhenTargetIsAlreadyComplete() {
        withTempDir { root ->
            val legacyDir = File(root, "legacy").apply { mkdirs() }
            val targetDir = File(root, "target").apply { mkdirs() }
            File(targetDir, "gainful.db").writeText("complete")
            File(targetDir, ".gainful.db.migrating").writeText("")

            val migrated =
                migrateLegacyFileIfNeeded(
                    legacyDir = legacyDir,
                    targetDir = targetDir,
                    fileName = "gainful.db",
                )

            assertFalse(migrated)
            assertEquals("complete", File(targetDir, "gainful.db").readText())
            assertFalse(File(targetDir, ".gainful.db.migrating").exists())
        }
    }

    private fun withTempDir(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("gainful-desktop-data-test").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }
}
