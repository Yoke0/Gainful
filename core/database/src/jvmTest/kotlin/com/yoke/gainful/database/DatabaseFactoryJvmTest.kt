package com.yoke.gainful.database

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DatabaseFactoryJvmTest {
    @Test
    fun migratesLegacyDatabaseAndSidecars() {
        withTempDir { root ->
            val legacyDir = File(root, "legacy").apply { mkdirs() }
            val dataDir = File(root, "data").apply { mkdirs() }
            File(legacyDir, DATABASE_NAME).writeText("db")
            File(legacyDir, "$DATABASE_NAME-wal").writeText("wal")
            File(legacyDir, "$DATABASE_NAME-shm").writeText("shm")

            getDatabaseBuilder(dataDir = dataDir, legacyDir = legacyDir)

            assertEquals("db", File(dataDir, DATABASE_NAME).readText())
            assertEquals("wal", File(dataDir, "$DATABASE_NAME-wal").readText())
            assertEquals("shm", File(dataDir, "$DATABASE_NAME-shm").readText())
            assertFalse(File(legacyDir, DATABASE_NAME).exists())
            assertTrue(File(legacyDir, "$DATABASE_NAME.migrated").exists())
        }
    }

    @Test
    fun doesNotOverwriteExistingDatabase() {
        withTempDir { root ->
            val legacyDir = File(root, "legacy").apply { mkdirs() }
            val dataDir = File(root, "data").apply { mkdirs() }
            File(legacyDir, DATABASE_NAME).writeText("legacy")
            File(dataDir, DATABASE_NAME).writeText("current")

            getDatabaseBuilder(dataDir = dataDir, legacyDir = legacyDir)

            assertEquals("current", File(dataDir, DATABASE_NAME).readText())
            assertEquals("legacy", File(legacyDir, DATABASE_NAME).readText())
        }
    }

    private fun withTempDir(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("gainful-database-factory-test").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }
}
