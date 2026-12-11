package com.yoke.gainful.domain.usecase.quote

import com.yoke.gainful.data.repository.KLineCacheRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class EnsureKLinesUseCaseTest {
    @Test
    fun emptyCacheRequestsFullHistoryAndStoresFetchedBars() =
        runTest {
            val market = FakeMarket(kLines = { _, _, _, _ -> listOf(kline("2024-01-02")) })
            val cache = FakeKLineCache()
            val useCase = EnsureKLinesUseCase(market, cache)

            val result = useCase(assetId = "600519", quoteId = "1.600519", period = KLinePeriod.DAILY, fqType = FqType.NONE)

            assertEquals(listOf("2024-01-02"), result.map { it.date })
            val request = market.requests.single()
            assertEquals("1.600519", request.secId)
            assertEquals(KLinePeriod.DAILY, request.period)
            assertEquals(FqType.NONE, request.fqType)
            assertEquals("0", request.startDate)
            assertEquals("20500101", request.endDate)
            assertEquals(listOf(kline("2024-01-02")), cache.inserted.single().second)
        }

    @Test
    fun cachedBarsRequestIncrementalTailFromLatestDate() =
        runTest {
            val cache = FakeKLineCache()
            cache.bars["600519" to KLinePeriod.DAILY] =
                mutableListOf(kline("2024-01-02", close = 10.0), kline("2024-01-05", close = 11.0))
            val market =
                FakeMarket(
                    kLines = { _, _, _, _ ->
                        listOf(kline("2024-01-05", close = 12.0), kline("2024-01-08", close = 13.0))
                    },
                )

            val result =
                EnsureKLinesUseCase(market, cache)(
                    assetId = "600519",
                    quoteId = "1.600519",
                    period = KLinePeriod.DAILY,
                    fqType = FqType.NONE,
                )

            assertEquals("20240105", market.requests.single().startDate)
            assertEquals(
                listOf("2024-01-02", "2024-01-05", "2024-01-08"),
                result.map { it.date },
            )
            assertEquals(12.0, result[1].close)
        }

    @Test
    fun adjustedHistoryRefreshesEntireCachedRangeAfterCorporateAction() =
        runTest {
            for (fqType in listOf(FqType.QFQ, FqType.HFQ)) {
                val cache = FakeKLineCache()
                cache.bars["600519" to KLinePeriod.DAILY] =
                    mutableListOf(kline("2024-01-02", 10.0), kline("2024-01-05", 11.0))
                val market =
                    FakeMarket(kLines = { _, _, _, _ ->
                        listOf(kline("2024-01-02", 9.0), kline("2024-01-05", 10.0))
                    })

                val result =
                    EnsureKLinesUseCase(market, cache)(
                        "600519",
                        "1.600519",
                        KLinePeriod.DAILY,
                        fqType,
                        initialStartDate = "20240103",
                        endDate = "20240104",
                    )

                assertEquals("20240102", market.requests.single().startDate)
                assertEquals("20240105", market.requests.single().endDate)
                assertEquals(listOf(9.0, 10.0), result.map { it.close })
            }
        }

    @Test
    fun weeklyRefreshReplacesMovingUnfinishedDateAndStartsOnMonday() =
        runTest {
            val cache = FakeKLineCache()
            cache.bars["600519" to KLinePeriod.WEEKLY] =
                mutableListOf(kline("2024-01-05"), kline("2024-01-10", 11.0))
            val market = FakeMarket(kLines = { _, _, _, _ -> listOf(kline("2024-01-12", 12.0)) })
            val useCase = EnsureKLinesUseCase(market, cache)

            val result = useCase("600519", "1.600519", KLinePeriod.WEEKLY, FqType.NONE)

            assertEquals("20240108", market.requests.single().startDate)
            assertEquals(listOf("2024-01-05", "2024-01-12"), result.map { it.date })
            assertEquals(result, useCase.cached("600519", KLinePeriod.WEEKLY, FqType.NONE))
            assertEquals("2024-01-08", cache.replacedFrom.single())
        }

    @Test
    fun monthlyRefreshReplacesMovingUnfinishedDateAcrossYearBoundary() =
        runTest {
            val cache = FakeKLineCache()
            cache.bars["600519" to KLinePeriod.MONTHLY] =
                mutableListOf(kline("2023-12-29"), kline("2024-01-10", 11.0))
            val market = FakeMarket(kLines = { _, _, _, _ -> listOf(kline("2024-01-31", 12.0)) })
            val useCase = EnsureKLinesUseCase(market, cache)

            val result = useCase("600519", "1.600519", KLinePeriod.MONTHLY, FqType.NONE)

            assertEquals("20240101", market.requests.single().startDate)
            assertEquals(listOf("2023-12-29", "2024-01-31"), result.map { it.date })
            assertEquals(result, useCase.cached("600519", KLinePeriod.MONTHLY, FqType.NONE))
        }

    @Test
    fun emptyCacheIgnoresStaleHistoryMarkerWhenFullHistoryIsRequested() =
        runTest {
            val cache = FakeKLineCache()
            cache.fullHistory += "600519" to KLinePeriod.DAILY
            val market = FakeMarket()

            EnsureKLinesUseCase(market, cache)(
                "600519",
                "1.600519",
                KLinePeriod.DAILY,
                FqType.NONE,
                initialStartDate = "20240101",
                ensureFullHistory = true,
            )

            assertEquals("0", market.requests.single().startDate)
        }

    @Test
    fun networkFailureReturnsCachedBarsWithoutWriting() =
        runTest {
            val cache = FakeKLineCache()
            cache.bars["600519" to KLinePeriod.DAILY] = mutableListOf(kline("2024-01-02"))
            val market = FakeMarket(kLines = { _, _, _, _ -> error("offline") })

            val result =
                EnsureKLinesUseCase(market, cache)(
                    assetId = "600519",
                    quoteId = "1.600519",
                    period = KLinePeriod.DAILY,
                    fqType = FqType.NONE,
                )

            assertEquals(listOf(kline("2024-01-02")), result)
            assertTrue(cache.inserted.isEmpty())
        }

    @Test
    fun fullHistoryMarkerSwitchesLaterRequestsToIncremental() =
        runTest {
            val cache = FakeKLineCache()
            val market = FakeMarket(kLines = { _, _, startDate, _ -> listOf(kline("2024-01-02")) })
            val useCase = EnsureKLinesUseCase(market, cache)

            useCase("600519", "1.600519", KLinePeriod.DAILY, FqType.NONE, ensureFullHistory = true)
            useCase("600519", "1.600519", KLinePeriod.DAILY, FqType.NONE, ensureFullHistory = true)

            assertEquals(listOf("0", "20240102"), market.requests.map { it.startDate })
            assertEquals(listOf("600519" to KLinePeriod.DAILY), cache.marked)
        }

    @Test
    fun failedFullHistoryFetchIsNotMarked() =
        runTest {
            val cache = FakeKLineCache()
            val market = FakeMarket(kLines = { _, _, _, _ -> error("offline") })

            EnsureKLinesUseCase(market, cache)(
                assetId = "600519",
                quoteId = "1.600519",
                period = KLinePeriod.DAILY,
                fqType = FqType.NONE,
                ensureFullHistory = true,
            )

            assertTrue(cache.marked.isEmpty())
        }

    @Test
    fun initialStartDateIsUsedWhenCacheIsEmpty() =
        runTest {
            val market = FakeMarket(kLines = { _, _, _, _ -> listOf(kline("2025-01-06")) })
            val cache = FakeKLineCache()

            EnsureKLinesUseCase(market, cache)(
                assetId = "600519",
                quoteId = "1.600519",
                period = KLinePeriod.DAILY,
                fqType = FqType.NONE,
                initialStartDate = "20250101",
                endDate = "20250301",
            )

            assertEquals("20250101", market.requests.single().startDate)
            assertEquals("20250301", market.requests.single().endDate)
        }

    @Test
    fun earlierInitialStartDateBackfillsBeforeCachedPrefix() =
        runTest {
            val cache = FakeKLineCache()
            cache.bars["600519" to KLinePeriod.DAILY] = mutableListOf(kline("2024-03-01"))
            val market = FakeMarket(kLines = { _, _, _, _ -> listOf(kline("2024-01-05")) })

            EnsureKLinesUseCase(market, cache)(
                assetId = "600519",
                quoteId = "1.600519",
                period = KLinePeriod.DAILY,
                fqType = FqType.NONE,
                initialStartDate = "20240101",
            )

            assertEquals("20240101", market.requests.single().startDate)
        }

    @Test
    fun minuteDatesUseDayGranularityForIncrementalStart() =
        runTest {
            val cache = FakeKLineCache()
            cache.bars["600519" to KLinePeriod.MIN_5] = mutableListOf(kline("2024-01-05 10:30"))
            val market = FakeMarket(kLines = { _, _, _, _ -> emptyList() })

            EnsureKLinesUseCase(market, cache)("600519", "1.600519", KLinePeriod.MIN_5, FqType.NONE)

            assertEquals("20240105", market.requests.single().startDate)
        }

    @Test
    fun blankQuoteIdReturnsCacheWithoutNetwork() =
        runTest {
            val cache = FakeKLineCache()
            cache.bars["600519" to KLinePeriod.DAILY] = mutableListOf(kline("2024-01-02"))
            val market = FakeMarket()

            val result = EnsureKLinesUseCase(market, cache)("600519", " ", KLinePeriod.DAILY, FqType.NONE)

            assertEquals(listOf("2024-01-02"), result.map { it.date })
            assertTrue(market.requests.isEmpty())
        }

    @Test
    fun insertFailureStillReturnsMergedBarsAndSkipsFullHistoryMarker() =
        runTest {
            val cache = FakeKLineCache(writeFailure = IllegalStateException("disk full"))
            val market = FakeMarket(kLines = { _, _, _, _ -> listOf(kline("2024-01-02")) })

            val result =
                EnsureKLinesUseCase(market, cache)(
                    assetId = "600519",
                    quoteId = "1.600519",
                    period = KLinePeriod.DAILY,
                    fqType = FqType.NONE,
                    ensureFullHistory = true,
                )

            assertEquals(listOf("2024-01-02"), result.map { it.date })
            assertTrue(cache.marked.isEmpty())
        }

    @Test
    fun cancellationPropagates() =
        runTest {
            val market = FakeMarket(kLines = { _, _, _, _ -> throw CancellationException("cancelled") })

            assertFailsWith<CancellationException> {
                EnsureKLinesUseCase(market, FakeKLineCache())("600519", "1.600519", KLinePeriod.DAILY, FqType.NONE)
            }
        }

    private data class KLineRequest(
        val secId: String,
        val period: KLinePeriod,
        val fqType: FqType,
        val startDate: String,
        val endDate: String,
    )

    private class FakeMarket(
        private val kLines: suspend (String, KLinePeriod, String, String) -> List<KLine> =
            { _, _, _, _ -> emptyList() },
    ) : MarketRepository {
        val requests = mutableListOf<KLineRequest>()

        override suspend fun getQuote(secId: String): StockQuote? = error("unused")

        override suspend fun search(
            query: String,
            count: Int,
        ): List<Asset> = error("unused")

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> = error("unused")

        override suspend fun getTrends(secId: String): List<StockTrend> = error("unused")

        override suspend fun getKLines(
            secId: String,
            period: KLinePeriod,
            fqType: FqType,
            startDate: String,
            endDate: String,
        ): List<KLine> {
            requests += KLineRequest(secId, period, fqType, startDate, endDate)
            return kLines(secId, period, startDate, endDate)
        }
    }

    private class FakeKLineCache(
        private val writeFailure: Exception? = null,
    ) : KLineCacheRepository {
        val bars = mutableMapOf<Pair<String, KLinePeriod>, MutableList<KLine>>()
        val fullHistory = mutableSetOf<Pair<String, KLinePeriod>>()
        val inserted = mutableListOf<Pair<String, List<KLine>>>()
        val marked = mutableListOf<Pair<String, KLinePeriod>>()
        val replacedFrom = mutableListOf<String>()

        val requestedFqTypes = mutableListOf<FqType>()

        override suspend fun getByAssetId(
            assetId: String,
            period: KLinePeriod,
            fqType: FqType,
        ): List<KLine> {
            requestedFqTypes += fqType
            return bars[assetId to period].orEmpty()
        }

        override suspend fun getByAssetIdAndDate(
            assetId: String,
            date: String,
            period: KLinePeriod,
            fqType: FqType,
        ): KLine? = bars[assetId to period]?.firstOrNull { it.date == date }

        override suspend fun insertAll(
            assetId: String,
            klines: List<KLine>,
            period: KLinePeriod,
            fqType: FqType,
        ) {
            writeFailure?.let { throw it }
            inserted += assetId to klines
            val key = assetId to period
            bars[key] = ((bars[key].orEmpty() + klines).associateBy { it.date }.values.sortedBy { it.date }).toMutableList()
        }

        override suspend fun replaceFromDate(
            assetId: String,
            startDate: String,
            klines: List<KLine>,
            period: KLinePeriod,
            fqType: FqType,
        ) {
            writeFailure?.let { throw it }
            replacedFrom += startDate
            val key = assetId to period
            bars[key] = bars[key].orEmpty().filter { it.date < startDate }.toMutableList()
            insertAll(assetId, klines, period, fqType)
        }

        override suspend fun deleteByAssetId(assetId: String) = Unit

        override suspend fun isFullHistoryLoaded(
            assetId: String,
            period: KLinePeriod,
            fqType: FqType,
        ): Boolean = (assetId to period) in fullHistory

        override suspend fun markFullHistoryLoaded(
            assetId: String,
            period: KLinePeriod,
            fqType: FqType,
        ) {
            marked += assetId to period
            fullHistory += assetId to period
        }
    }

    private companion object {
        fun kline(
            date: String,
            close: Double = 10.0,
        ) = KLine(
            date = date,
            open = close,
            close = close,
            high = close + 1.0,
            low = close - 1.0,
            volume = 100L,
            turnover = 1000.0,
            amplitude = 1.0,
            changePercent = 0.5,
            changeAmount = 0.1,
            turnoverRate = 0.2,
        )
    }
}
