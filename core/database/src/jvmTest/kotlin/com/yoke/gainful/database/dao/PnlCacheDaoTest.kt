package com.yoke.gainful.database.dao

import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.yoke.gainful.database.GainfulDatabase
import com.yoke.gainful.database.model.PnlCacheEntity
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PnlCacheDaoTest {
    @Test
    fun replaceAllRemovesOldRowsAndStoresNewRows() =
        runTest {
            val database = database()
            try {
                val dao = database.pnlCacheDao()
                dao.insertAll(listOf(entity("2026-11-03", 10.0), entity("2026-11-04", 20.0)))

                dao.replaceAll(listOf(entity("2026-11-05", 30.0)))

                val rows = dao.getByDateRange("2026-01-01", "2026-12-31").associate { it.date to it.pnl }
                assertEquals(mapOf("2026-11-05" to 30.0), rows)

                dao.replaceAll(emptyList())

                assertEquals(emptyList(), dao.getByDateRange("2026-01-01", "2026-12-31"))
            } finally {
                database.close()
            }
        }

    @Test
    fun replaceAllRollsBackDeletionWhenInsertFails() =
        runTest {
            val database = database()
            try {
                val dao = database.pnlCacheDao()
                val original = entity("2026-11-03", 10.0)
                dao.insertAll(listOf(original))
                database.useWriterConnection { connection ->
                    connection.usePrepared(
                        "CREATE TRIGGER reject_negative_pnl BEFORE INSERT ON pnl_cache " +
                            "WHEN NEW.pnl < 0 BEGIN SELECT RAISE(ABORT, 'invalid pnl'); END",
                    ) { it.step() }
                }

                assertFailsWith<Exception> {
                    dao.replaceAll(listOf(entity("2026-11-04", -1.0)))
                }

                assertEquals(listOf(original), dao.getByDateRange("2026-01-01", "2026-12-31"))
            } finally {
                database.close()
            }
        }

    private fun database(): GainfulDatabase =
        Room.inMemoryDatabaseBuilder<GainfulDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()

    private fun entity(date: String, pnl: Double) =
        PnlCacheEntity(
            date = date,
            pnl = pnl,
            lastUpdated = 1L,
        )
}
