package com.yoke.gainful.database

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GainfulDatabaseMigrationTest {
    @Test
    fun migration7To8PreservesLegacyDailyAdjustedBarsAndCreatesEmptyMetadata() {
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
}
