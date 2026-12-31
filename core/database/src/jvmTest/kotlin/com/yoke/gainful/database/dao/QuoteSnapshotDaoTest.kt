package com.yoke.gainful.database.dao

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.yoke.gainful.database.GainfulDatabase
import com.yoke.gainful.database.model.QuoteSnapshotEntity
import com.yoke.gainful.model.StockTrend
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class QuoteSnapshotDaoTest {
    @Test
    fun quoteOnlyWritePreservesTrendsFromCurrentSnapshot() =
        runTest {
            val database = database()
            try {
                val dao = database.quoteSnapshotDao()
                val currentTrends = listOf(StockTrend("09:30", 10.0), StockTrend("09:31", 11.0))
                dao.upsert(snapshot(price = 10.0, updatedAt = 100L, trends = currentTrends))

                dao.upsertQuote(snapshot(price = 12.0, updatedAt = 200L, trends = listOf(StockTrend("stale", 1.0))))

                val result = dao.getByQuoteIds(listOf("1.asset")).single()
                assertEquals(12.0, result.latestPrice)
                assertEquals(200L, result.lastUpdated)
                assertEquals(currentTrends, result.trendData)
            } finally {
                database.close()
            }
        }

    @Test
    fun quoteOnlyWriteSkipsSnapshotNewerThanRequestStart() =
        runTest {
            val database = database()
            try {
                val dao = database.quoteSnapshotDao()
                val current = snapshot(price = 12.0, updatedAt = 300L, trends = listOf(StockTrend("09:31", 12.0)))
                dao.upsert(current)

                dao.upsertQuote(snapshot(price = 10.0, updatedAt = 200L))

                assertEquals(current, dao.getByQuoteIds(listOf("1.asset")).single())
            } finally {
                database.close()
            }
        }

    @Test
    fun quoteOnlyWriteCreatesAbsentSnapshotWithoutSuppliedTrends() =
        runTest {
            val database = database()
            try {
                val dao = database.quoteSnapshotDao()
                dao.upsertQuote(snapshot(price = 12.0, updatedAt = 200L, trends = listOf(StockTrend("stale", 1.0))))

                val result = dao.getByQuoteIds(listOf("1.asset")).single()
                assertEquals(12.0, result.latestPrice)
                assertEquals(200L, result.lastUpdated)
                assertEquals(emptyList(), result.trendData)
            } finally {
                database.close()
            }
        }

    @Test
    fun olderFullSnapshotCannotOverwriteNewerQuoteOnlyWrite() =
        runTest {
            val database = database()
            try {
                val dao = database.quoteSnapshotDao()
                val trends = listOf(StockTrend("09:31", 12.0))
                dao.upsert(snapshot(price = 10.0, updatedAt = 100L, trends = trends))
                dao.upsertQuote(snapshot(price = 12.0, updatedAt = 300L))
                val current = dao.getByQuoteIds(listOf("1.asset")).single()

                dao.upsert(snapshot(price = 9.0, updatedAt = 200L, trends = listOf(StockTrend("stale", 9.0))))

                assertEquals(current, dao.getByQuoteIds(listOf("1.asset")).single())
            } finally {
                database.close()
            }
        }

    @Test
    fun fullSnapshotBatchSkipsOlderQuoteAndStillWritesOtherSnapshots() =
        runTest {
            val database = database()
            try {
                val dao = database.quoteSnapshotDao()
                dao.upsertQuote(snapshot(price = 12.0, updatedAt = 300L))
                val current = dao.getByQuoteIds(listOf("1.asset")).single()
                val other = snapshot(price = 20.0, updatedAt = 200L).copy(quoteId = "1.other", code = "other")

                dao.upsertAll(listOf(snapshot(price = 9.0, updatedAt = 200L), other))

                assertEquals(current, dao.getByQuoteIds(listOf("1.asset")).single())
                assertEquals(other, dao.getByQuoteIds(listOf("1.other")).single())
            } finally {
                database.close()
            }
        }

    @Test
    fun newerFullSnapshotUpdatesQuoteAndTrendsAfterQuoteOnlyWrite() =
        runTest {
            val database = database()
            try {
                val dao = database.quoteSnapshotDao()
                dao.upsertQuote(snapshot(price = 12.0, updatedAt = 300L))
                val newer = snapshot(price = 13.0, updatedAt = 400L, trends = listOf(StockTrend("09:32", 13.0)))

                dao.upsertAll(listOf(newer))

                assertEquals(newer, dao.getByQuoteIds(listOf("1.asset")).single())
            } finally {
                database.close()
            }
        }

    @Test
    fun updateTrendsPreservesNewerQuoteAndItsTimestamp() =
        runTest {
            val database = database()
            try {
                val dao = database.quoteSnapshotDao()
                dao.upsertQuote(snapshot(price = 12.0, updatedAt = 300L))
                val trends = listOf(StockTrend("09:31", 12.0), StockTrend("09:32", 13.0))

                dao.updateTrends("1.asset", trends)

                val result = dao.getByQuoteIds(listOf("1.asset")).single()
                assertEquals(12.0, result.latestPrice)
                assertEquals(300L, result.lastUpdated)
                assertEquals(trends, result.trendData)
            } finally {
                database.close()
            }
        }

    @Test
    fun updateTrendsDoesNotCreateMissingSnapshot() =
        runTest {
            val database = database()
            try {
                val dao = database.quoteSnapshotDao()

                dao.updateTrends("1.missing", listOf(StockTrend("09:31", 12.0)))

                assertEquals(emptyList(), dao.getByQuoteIds(listOf("1.missing")))
            } finally {
                database.close()
            }
        }

    private fun database(): GainfulDatabase =
        Room.inMemoryDatabaseBuilder<GainfulDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()

    private fun snapshot(price: Double, updatedAt: Long, trends: List<StockTrend> = emptyList()) =
        QuoteSnapshotEntity(
            quoteId = "1.asset",
            code = "asset",
            name = "Asset",
            latestPrice = price,
            changePercent = 1.0,
            changeAmount = 0.1,
            high = 13.0,
            low = 9.0,
            open = 10.0,
            preClose = 10.0,
            volume = 100L,
            turnover = 1000.0,
            amplitude = 2.0,
            turnoverRate = 3.0,
            peDynamic = 20.0,
            totalMarketCap = 10000.0,
            circulatingMarketCap = 9000.0,
            pb = 2.0,
            industry = "Industry",
            trendData = trends,
            lastUpdated = updatedAt,
        )
}
