package com.yoke.gainful.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GainfulDatabaseMigrationTest {
    @Test
    fun migration7To8PreservesLegacyDailyAdjustedBarsAndCreatesEmptyMetadata() =
        runTest {
            val connection = BundledSQLiteDriver().open(":memory:")
            try {
                GainfulDatabase.MIGRATION_4_5.migrate(connection)
                connection.execSQL(
                    "INSERT INTO kline_cache VALUES ('asset', '2024-01-02', 10.0, 11.0, 12.0, 9.0, 100, 1000.0, 10.0, 1.0, 123)",
                )

                GainfulDatabase.MIGRATION_7_8.migrate(connection)

                connection.prepare(
                    "SELECT asset_id, fq_type, period, date, open, close, high, low, volume, turnover, " +
                        "amplitude, change_percent, change_amount, turnover_rate, last_updated FROM kline_cache",
                ).use { row ->
                    assertTrue(row.step())
                    assertEquals("asset", row.getText(0))
                    assertEquals(1L, row.getLong(1))
                    assertEquals(101L, row.getLong(2))
                    assertEquals("2024-01-02", row.getText(3))
                    assertEquals(10.0, row.getDouble(4))
                    assertEquals(11.0, row.getDouble(5))
                    assertEquals(12.0, row.getDouble(6))
                    assertEquals(9.0, row.getDouble(7))
                    assertEquals(100L, row.getLong(8))
                    assertEquals(1000.0, row.getDouble(9))
                    assertEquals(0.0, row.getDouble(10))
                    assertEquals(10.0, row.getDouble(11))
                    assertEquals(1.0, row.getDouble(12))
                    assertEquals(0.0, row.getDouble(13))
                    assertEquals(123L, row.getLong(14))
                    assertFalse(row.step())
                }
                connection.prepare("SELECT COUNT(*) FROM kline_cache_meta").use { row ->
                    assertTrue(row.step())
                    assertEquals(0L, row.getLong(0))
                }
                // The same date can now coexist across adjustment types and chart periods.
                connection.execSQL(
                    "INSERT INTO kline_cache SELECT asset_id, 0, period, date, open, close, high, low, volume, " +
                        "turnover, amplitude, change_percent, change_amount, turnover_rate, last_updated FROM kline_cache WHERE fq_type = 1",
                )
                connection.execSQL(
                    "INSERT INTO kline_cache SELECT asset_id, fq_type, 102, date, open, close, high, low, volume, " +
                        "turnover, amplitude, change_percent, change_amount, turnover_rate, last_updated FROM kline_cache WHERE fq_type = 0",
                )
                connection.prepare("SELECT COUNT(*) FROM kline_cache").use { row ->
                    assertTrue(row.step())
                    assertEquals(3L, row.getLong(0))
                }
            } finally {
                connection.close()
            }
        }

    @Test
    fun migrationFromVersion8_opensWithRoomAndValidatesVersion10Schema() =
        runTest {
            val dbFile = Files.createTempFile("gainful-migration-8-9", ".db").toFile()
            try {
                // Build a real version-8 database by running the historical migrations on top of
                // the original v1 tables, then let Room open it and validate the migrated schema.
                val connection = BundledSQLiteDriver().open(dbFile.absolutePath)
                try {
                    connection.execSQL(
                        "CREATE TABLE IF NOT EXISTS `assets` (`inner_code` TEXT NOT NULL, `code` TEXT NOT NULL, " +
                            "`name` TEXT NOT NULL, `pinYin` TEXT NOT NULL, `id` TEXT NOT NULL, `jys` TEXT NOT NULL, " +
                            "`classify` TEXT NOT NULL, `market_type` TEXT NOT NULL, `type_name` TEXT NOT NULL, " +
                            "`security_type` TEXT NOT NULL, `market` INTEGER NOT NULL, `type_us` TEXT NOT NULL, " +
                            "`quote_id` TEXT NOT NULL, `unified_code` TEXT NOT NULL, PRIMARY KEY(`inner_code`))",
                    )
                    connection.execSQL(
                        "CREATE TABLE IF NOT EXISTS `transactions` (`id` TEXT NOT NULL, `asset_id` TEXT NOT NULL, " +
                            "`type` INTEGER NOT NULL, `quantity` REAL NOT NULL, `price` REAL NOT NULL, " +
                            "`fee` REAL NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                    )
                    connection.execSQL(
                        "INSERT INTO transactions VALUES ('legacy-tx', '600519', 0, 10.0, 100.0, 5.0, 111)",
                    )
                    listOf(
                        GainfulDatabase.MIGRATION_1_2,
                        GainfulDatabase.MIGRATION_2_3,
                        GainfulDatabase.MIGRATION_3_4,
                        GainfulDatabase.MIGRATION_4_5,
                        GainfulDatabase.MIGRATION_5_6,
                        GainfulDatabase.MIGRATION_6_7,
                        GainfulDatabase.MIGRATION_7_8,
                    ).forEach { it.migrate(connection) }
                    connection.execSQL(
                        "INSERT INTO sync_queue (entity_type, entity_id, operation, created_at) " +
                            "VALUES ('transaction', 'legacy-tx', 'CREATE', 444)",
                    )
                    connection.execSQL("PRAGMA user_version = 8")
                } finally {
                    connection.close()
                }

                val database =
                    createDatabase(
                        Room.databaseBuilder<GainfulDatabase>(name = dbFile.absolutePath).setDriver(BundledSQLiteDriver()),
                    )
                try {
                    // Opening the database runs MIGRATION_8_9 and MIGRATION_9_10 and validates
                    // the full v10 schema.
                    val legacy = database.transactionDao().getById("legacy-tx")
                    assertEquals(111L, legacy?.timestamp)
                    assertEquals(111L, legacy?.updatedAt)
                    assertEquals(111L, legacy?.tradeDate)
                    assertEquals(LEGACY_ACCOUNT_ID, legacy?.accountId)

                    val queueItem = database.syncQueueDao().getAll().single()
                    assertEquals("legacy-tx", queueItem.entityId)
                    assertEquals(LEGACY_ACCOUNT_ID, queueItem.accountId)
                    assertEquals(0, queueItem.retryCount)
                    assertEquals(0L, queueItem.nextAttemptAt)
                    assertNull(queueItem.failedAt)

                    assertFalse(database.transactionMigrationDao().hasBackup())
                    val backup = database.transactionMigrationDao().backupAndClearTransactions()
                    assertEquals(listOf("legacy-tx"), backup.map { it.id })
                    // The legacy row still has queued work, so the backup keeps it local for the
                    // post-migration queue push instead of dropping it.
                    assertTrue(database.transactionDao().hasAny())
                    assertTrue(database.transactionMigrationDao().hasBackup())
                    database.syncQueueDao().deleteAll()
                    database.transactionMigrationDao().backupAndClearTransactions()
                    assertFalse(database.transactionDao().hasAny())
                    assertTrue(database.transactionMigrationDao().hasBackup())
                } finally {
                    database.close()
                }
            } finally {
                Files.deleteIfExists(dbFile.toPath())
            }
        }

    @Test
    fun migration8To9AddsMigrationBackupTableAndSyncQueueRetryColumns() =
        runTest {
            val connection = BundledSQLiteDriver().open(":memory:")
            try {
                // Schema version 8 tables relevant to the migration (copied from schemas/8.json).
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `transactions` (`id` TEXT NOT NULL, `asset_id` TEXT NOT NULL, " +
                        "`type` INTEGER NOT NULL, `quantity` REAL NOT NULL, `price` REAL NOT NULL, `amount` REAL NOT NULL, " +
                        "`trade_date` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY(`id`))",
                )
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sync_queue` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`entity_type` TEXT NOT NULL, `entity_id` TEXT NOT NULL, `operation` TEXT NOT NULL, `created_at` INTEGER NOT NULL)",
                )
                connection.execSQL(
                    "INSERT INTO transactions VALUES ('tx-1', '600519', 0, 10.0, 100.0, 1000.0, 111, 222, 333)",
                )
                connection.execSQL(
                    "INSERT INTO sync_queue (entity_type, entity_id, operation, created_at) VALUES ('transaction', 'tx-1', 'CREATE', 444)",
                )

                GainfulDatabase.MIGRATION_8_9.migrate(connection)

                connection.prepare("SELECT COUNT(*) FROM transactions").use { row ->
                    assertTrue(row.step())
                    assertEquals(1L, row.getLong(0))
                }
                connection.prepare("SELECT COUNT(*) FROM transaction_migration_backup").use { row ->
                    assertTrue(row.step())
                    assertEquals(0L, row.getLong(0))
                }
                // Existing queue items receive safe retry defaults.
                connection.prepare("SELECT entity_id, operation, retry_count, next_attempt_at, failed_at FROM sync_queue").use { row ->
                    assertTrue(row.step())
                    assertEquals("tx-1", row.getText(0))
                    assertEquals("CREATE", row.getText(1))
                    assertEquals(0L, row.getLong(2))
                    assertEquals(0L, row.getLong(3))
                    assertTrue(row.isNull(4))
                    assertFalse(row.step())
                }
                // New columns and the backup table are writable.
                connection.execSQL(
                    "UPDATE sync_queue SET retry_count = 2, next_attempt_at = 500, failed_at = 450 WHERE entity_id = 'tx-1'",
                )
                connection.execSQL(
                    "INSERT INTO transaction_migration_backup VALUES ('tx-1', '600519', 0, 10.0, 100.0, 1000.0, 111, 222, 333)",
                )
                connection.prepare("SELECT retry_count, next_attempt_at, failed_at FROM sync_queue").use { row ->
                    assertTrue(row.step())
                    assertEquals(2L, row.getLong(0))
                    assertEquals(500L, row.getLong(1))
                    assertEquals(450L, row.getLong(2))
                }
            } finally {
                connection.close()
            }
        }
}
