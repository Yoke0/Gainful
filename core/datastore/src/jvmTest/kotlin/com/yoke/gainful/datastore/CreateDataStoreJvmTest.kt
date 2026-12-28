package com.yoke.gainful.datastore

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CreateDataStoreJvmTest {
    @Test
    fun migratesLegacyDataStore() {
        withTempDir { root ->
            val legacyDir = File(root, "legacy").apply { mkdirs() }
            val dataDir = File(root, "data").apply { mkdirs() }
            File(legacyDir, DATASTORE_FILE).writeText("legacy")

            val path = getDataStorePath(dataDir = dataDir, legacyDir = legacyDir)()

            assertEquals(File(dataDir, DATASTORE_FILE).absolutePath, path.toString())
            assertEquals("legacy", File(dataDir, DATASTORE_FILE).readText())
            assertFalse(File(legacyDir, DATASTORE_FILE).exists())
            assertTrue(File(legacyDir, "$DATASTORE_FILE.migrated").exists())
        }
    }

    @Test
    fun doesNotOverwriteExistingDataStore() {
        withTempDir { root ->
            val legacyDir = File(root, "legacy").apply { mkdirs() }
            val dataDir = File(root, "data").apply { mkdirs() }
            File(legacyDir, DATASTORE_FILE).writeText("legacy")
            File(dataDir, DATASTORE_FILE).writeText("current")

            val path = getDataStorePath(dataDir = dataDir, legacyDir = legacyDir)()

            assertEquals(File(dataDir, DATASTORE_FILE).absolutePath, path.toString())
            assertEquals("current", File(dataDir, DATASTORE_FILE).readText())
            assertEquals("legacy", File(legacyDir, DATASTORE_FILE).readText())
        }
    }

    private fun withTempDir(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("gainful-datastore-factory-test").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }
}
