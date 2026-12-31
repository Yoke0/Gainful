package com.yoke.gainful.database.dao

import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.yoke.gainful.database.GainfulDatabase
import com.yoke.gainful.database.model.KLineCacheEntity
import com.yoke.gainful.database.model.KLineCacheMetaEntity
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class KLineCacheDaoTest {
    @Test
    fun replaceTailRemovesMovingPeriodDateAndPreservesOtherPartitions() =
        runTest {
            val database = database()
            try {
                val dao = database.kLineCacheDao()
                dao.insertAll(
                    listOf(
                        bar("2026-12-04"),
                        bar("2026-12-09"),
                        bar("2026-12-09", assetId = "other"),
                        bar("2026-12-09", fqType = 1),
                        bar("2026-12-09", period = 101),
                    ),
                )

                dao.replaceFromDate("asset", 0, 102, "2026-12-07", listOf(bar("2026-12-11")))

                assertEquals(listOf("2026-12-04", "2026-12-11"), dao.getByAssetIdAndPeriod("asset", 0, 102).map { it.date })
                assertEquals(1, dao.getByAssetIdAndPeriod("other", 0, 102).size)
                assertEquals(1, dao.getByAssetIdAndPeriod("asset", 1, 102).size)
                assertEquals(1, dao.getByAssetIdAndPeriod("asset", 0, 101).size)
            } finally {
                database.close()
            }
        }

    @Test
    fun replaceTailRollsBackDeletionWhenInsertFails() =
        runTest {
            val database = database()
            try {
                val dao = database.kLineCacheDao()
                val original = bar("2026-12-09")
                dao.insertAll(listOf(original))
                database.useWriterConnection { connection ->
                    connection.usePrepared(
                        "CREATE TRIGGER reject_negative_close BEFORE INSERT ON kline_cache " +
                            "WHEN NEW.close < 0 BEGIN SELECT RAISE(ABORT, 'invalid close'); END",
                    ) { it.step() }
                }

                assertFailsWith<Exception> {
                    dao.replaceFromDate("asset", 0, 102, "2026-12-07", listOf(bar("2026-12-11").copy(close = -1.0)))
                }

                assertEquals(listOf(original), dao.getByAssetIdAndPeriod("asset", 0, 102))
            } finally {
                database.close()
            }
        }

    @Test
    fun deleteAssetClearsAllBarsAndMetadataButPreservesOtherAssets() =
        runTest {
            val database = database()
            try {
                val dao = database.kLineCacheDao()
                val metaDao = database.kLineCacheMetaDao()
                dao.insertAll(listOf(bar("2026-12-09"), bar("2026-12-09", fqType = 1), bar("2026-12-09", assetId = "other")))
                metaDao.upsert(metadata("asset", 0))
                metaDao.upsert(metadata("asset", 1))
                metaDao.upsert(metadata("other", 0))

                dao.deleteByAssetId("asset")

                assertEquals(emptyList(), dao.getByAssetIdAndPeriod("asset", 0, 102))
                assertEquals(emptyList(), dao.getByAssetIdAndPeriod("asset", 1, 102))
                assertNull(metaDao.isFullHistoryLoaded("asset", 0, 102))
                assertNull(metaDao.isFullHistoryLoaded("asset", 1, 102))
                assertEquals(1, dao.getByAssetIdAndPeriod("other", 0, 102).size)
                assertEquals(true, metaDao.isFullHistoryLoaded("other", 0, 102))
            } finally {
                database.close()
            }
        }

    @Test
    fun deleteAssetRollsBackBarsWhenMetadataDeletionFails() =
        runTest {
            val database = database()
            try {
                val dao = database.kLineCacheDao()
                val metaDao = database.kLineCacheMetaDao()
                val original = bar("2026-12-09")
                dao.insertAll(listOf(original))
                metaDao.upsert(metadata("asset", 0))
                database.useWriterConnection { connection ->
                    connection.usePrepared(
                        "CREATE TRIGGER reject_metadata_delete BEFORE DELETE ON kline_cache_meta " +
                            "BEGIN SELECT RAISE(ABORT, 'delete blocked'); END",
                    ) { it.step() }
                }

                assertFailsWith<Exception> { dao.deleteByAssetId("asset") }

                assertEquals(listOf(original), dao.getByAssetIdAndPeriod("asset", 0, 102))
                assertEquals(true, metaDao.isFullHistoryLoaded("asset", 0, 102))
            } finally {
                database.close()
            }
        }

    private fun database(): GainfulDatabase =
        Room.inMemoryDatabaseBuilder<GainfulDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()

    private fun metadata(assetId: String, fqType: Int) =
        KLineCacheMetaEntity(assetId = assetId, fqType = fqType, period = 102, fullHistory = true, lastUpdated = 1L)

    private fun bar(date: String, assetId: String = "asset", fqType: Int = 0, period: Int = 102) =
        KLineCacheEntity(
            assetId = assetId,
            fqType = fqType,
            period = period,
            date = date,
            open = 10.0,
            close = 11.0,
            high = 12.0,
            low = 9.0,
            volume = 100L,
            turnover = 1000.0,
            amplitude = 3.0,
            changePercent = 10.0,
            changeAmount = 1.0,
            turnoverRate = 2.0,
            lastUpdated = 1L,
        )
}
