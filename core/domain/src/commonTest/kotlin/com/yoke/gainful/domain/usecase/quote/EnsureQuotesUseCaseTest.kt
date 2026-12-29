package com.yoke.gainful.domain.usecase.quote

import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EnsureQuotesUseCaseTest {
    @Test
    fun invoke_skipsCachedBlankAndDuplicateIds() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository(listOf(snapshot(CACHED)))
            val requested = listOf(CACHED, NEW, NEW, " ")

            val written = EnsureQuotesUseCase(market, cache)(requested)

            assertEquals(1, written)
            assertEquals(listOf(listOf(NEW)), market.batchRequests)
            assertEquals(listOf(NEW), market.trendRequests)
            assertEquals(setOf(CACHED, NEW), cache.getByQuoteIds(requested).map { it.quoteId }.toSet())
        }

    @Test
    fun invoke_fetchesQuotesInBatchesAndFetchesTrends() =
        runTest {
            val ids = (100000..100050).map { "1.$it" }
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository()

            val written = EnsureQuotesUseCase(market, cache)(ids)

            assertEquals(ids.size, written)
            assertEquals(listOf(50, 1), market.batchRequests.map { it.size })
            assertEquals(ids, market.batchRequests.flatten())
            assertEquals(ids.toSet(), market.trendRequests.toSet())
            assertEquals(ids.size, market.trendRequests.size)
            assertEquals(ids.size, cache.getByQuoteIds(ids).size)
        }

    @Test
    fun invoke_recoversTrendsForQuoteOnlyCachedSnapshotWithoutRefetchingQuote() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository(listOf(snapshot(CACHED).copy(trends = emptyList())))

            val written = EnsureQuotesUseCase(market, cache)(listOf(CACHED))

            assertEquals(0, written)
            assertTrue(market.batchRequests.isEmpty())
            assertEquals(listOf(CACHED), market.trendRequests)
            assertEquals(listOf(StockTrend("09:30", 12.0)), cache.getByQuoteIds(listOf(CACHED)).single().trends)
        }

    @Test
    fun invoke_cachesQuoteWhenOptionalTrendsFail() =
        runTest {
            val market = FakeMarketRepository(trends = { error("trends unavailable") })
            val cache = FakeQuoteCacheRepository()

            val written = EnsureQuotesUseCase(market, cache)(listOf(NEW))

            assertEquals(1, written)
            assertEquals(listOf(listOf(NEW)), market.batchRequests)
            assertEquals(12.0, cache.getByQuoteIds(listOf(NEW)).single().quote.latestPrice)
            assertTrue(cache.getByQuoteIds(listOf(NEW)).single().trends.isEmpty())
        }

    @Test
    fun invoke_retainsOldTrendsWhenTrendsReturnEmpty() =
        runTest {
            val oldTrends = listOf(StockTrend("09:30", 11.0))
            val market = FakeMarketRepository(trends = { emptyList() })
            val cache = FakeQuoteCacheRepository(listOf(snapshot(CACHED, price = 10.0, trends = oldTrends)))

            val written = EnsureQuotesUseCase(market, cache)(listOf(CACHED), force = true)

            assertEquals(1, written)
            val result = cache.getByQuoteIds(listOf(CACHED)).single()
            assertEquals(12.0, result.quote.latestPrice)
            assertEquals(oldTrends, result.trends)
        }

    @Test
    fun invoke_isolatesFailedChunkAndStillWritesLaterChunks() =
        runTest {
            val ids = (100000..100050).map { "1.$it" }
            val market =
                FakeMarketRepository(
                    batch = { chunk ->
                        if (chunk.size == 50) error("first chunk unavailable")
                        chunk.map(::quote)
                    },
                )
            val cache = FakeQuoteCacheRepository()

            val written = EnsureQuotesUseCase(market, cache)(ids, refreshTrends = false)

            assertEquals(1, written)
            assertEquals(listOf(ids.last()), cache.getByQuoteIds(ids).map { it.quoteId })
            assertEquals(listOf(50, 1), market.batchRequests.map { it.size })
        }

    @Test
    fun invoke_preservesCachedSnapshotWhenBatchReturnsNothing() =
        runTest {
            val original = snapshot(CACHED, price = 10.0)
            val market = FakeMarketRepository(batch = { emptyList() })
            val cache = FakeQuoteCacheRepository(listOf(original))

            val written = EnsureQuotesUseCase(market, cache)(listOf(CACHED), force = true)

            assertEquals(0, written)
            assertEquals(original, cache.getByQuoteIds(listOf(CACHED)).single())
        }

    @Test
    fun invoke_filtersUnknownQuoteIdsFromBatchResponse() =
        runTest {
            val market = FakeMarketRepository(batch = { listOf(quote(CACHED), quote(NEW)) })
            val cache = FakeQuoteCacheRepository()

            val written = EnsureQuotesUseCase(market, cache)(listOf(CACHED), refreshTrends = false)

            assertEquals(1, written)
            assertEquals(listOf(CACHED), cache.getByQuoteIds(listOf(CACHED, NEW)).map { it.quoteId })
        }

    @Test
    fun invoke_refreshTrendsFalseOnlyRefreshesQuotes() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository(listOf(snapshot(CACHED).copy(trends = emptyList())))

            val written = EnsureQuotesUseCase(market, cache)(listOf(CACHED), force = true, refreshTrends = false)

            assertEquals(1, written)
            assertEquals(listOf(listOf(CACHED)), market.batchRequests)
            assertTrue(market.trendRequests.isEmpty())
            assertTrue(cache.getByQuoteIds(listOf(CACHED)).single().trends.isEmpty())
        }

    @Test
    fun invoke_propagatesQuoteCancellation() =
        runTest {
            val market = FakeMarketRepository(batch = { throw CancellationException("cancelled") })
            val cache = FakeQuoteCacheRepository()

            assertFailsWith<CancellationException> {
                EnsureQuotesUseCase(market, cache)(listOf(NEW))
            }
            assertTrue(cache.getByQuoteIds(listOf(NEW)).isEmpty())
        }

    @Test
    fun invoke_propagatesTrendCancellationAfterWritingQuote() =
        runTest {
            val market = FakeMarketRepository(trends = { throw CancellationException("cancelled") })
            val cache = FakeQuoteCacheRepository()

            assertFailsWith<CancellationException> {
                EnsureQuotesUseCase(market, cache)(listOf(NEW))
            }
            assertEquals(listOf(NEW), cache.getByQuoteIds(listOf(NEW)).map { it.quoteId })
        }

    @Test
    fun forcedRefreshWaitsForInitialLoadAndRemainsFinalSnapshot() =
        runTest {
            val initialQuoteStarted = CompletableDeferred<Unit>()
            val releaseInitialQuote = CompletableDeferred<Unit>()
            var requests = 0
            val market =
                FakeMarketRepository(
                    batch = { ids ->
                        requests++
                        if (requests == 1) {
                            initialQuoteStarted.complete(Unit)
                            releaseInitialQuote.await()
                            ids.map { quote(it, price = 10.0) }
                        } else {
                            ids.map { quote(it, price = 20.0) }
                        }
                    },
                )
            val cache = FakeQuoteCacheRepository()
            val useCase = EnsureQuotesUseCase(market, cache)
            val initial = async { useCase(listOf(CACHED), refreshTrends = false) }
            initialQuoteStarted.await()
            val forced = async { useCase(listOf(CACHED), force = true, refreshTrends = false) }
            runCurrent()

            assertEquals(1, requests)
            assertTrue(cache.getByQuoteIds(listOf(CACHED)).isEmpty())

            releaseInitialQuote.complete(Unit)
            assertEquals(1, initial.await())
            assertEquals(1, forced.await())
            assertEquals(2, requests)
            assertEquals(20.0, cache.getByQuoteIds(listOf(CACHED)).single().quote.latestPrice)
        }

    @Test
    fun concurrentInitialLoadsRecheckCacheAfterWaiting() =
        runTest {
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val market =
                FakeMarketRepository(
                    batch = { ids ->
                        started.complete(Unit)
                        release.await()
                        ids.map(::quote)
                    },
                )
            val cache = FakeQuoteCacheRepository()
            val useCase = EnsureQuotesUseCase(market, cache)
            val first = async { useCase(listOf(CACHED), refreshTrends = false) }
            started.await()
            val second = async { useCase(listOf(CACHED), refreshTrends = false) }
            release.complete(Unit)

            assertEquals(1, first.await())
            assertEquals(0, second.await())
            assertEquals(1, market.batchRequests.size)
            assertEquals(listOf(CACHED), market.batchRequests.single())
        }

    @Test
    fun cancellationReleasesBatchLockForSubsequentRefresh() =
        runTest {
            var requests = 0
            val market =
                FakeMarketRepository(
                    batch = { ids ->
                        requests++
                        if (requests == 1) throw CancellationException("cancelled")
                        ids.map(::quote)
                    },
                )
            val useCase = EnsureQuotesUseCase(market, FakeQuoteCacheRepository())

            assertFailsWith<CancellationException> { useCase(listOf(CACHED)) }
            assertEquals(1, useCase(listOf(CACHED), force = true, refreshTrends = false))
        }

    @Test
    fun forceWithMaxQuoteAgeReusesRecentlyCachedQuoteUntilItBecomesStale() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository(listOf(snapshot(CACHED, lastUpdated = 95_000L)))
            var now = 100_000L
            val useCase = EnsureQuotesUseCase(market, cache, now = { now })

            assertEquals(
                0,
                useCase(
                    listOf(CACHED),
                    force = true,
                    refreshTrends = false,
                    maxQuoteAgeMillis = 5_000L,
                ),
            )
            assertTrue(market.batchRequests.isEmpty())

            now = 101_000L
            assertEquals(
                1,
                useCase(
                    listOf(CACHED),
                    force = true,
                    refreshTrends = false,
                    maxQuoteAgeMillis = 5_000L,
                ),
            )
            assertEquals(1, market.batchRequests.size)
        }

    @Test
    fun forceWithMaxQuoteAgeStillFetchesMissingTrendsOnFreshSnapshot() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository(listOf(snapshot(CACHED, lastUpdated = 99_000L, trends = emptyList())))
            val useCase = EnsureQuotesUseCase(market, cache, now = { 100_000L })

            val written =
                useCase(
                    listOf(CACHED),
                    force = true,
                    refreshTrends = true,
                    maxQuoteAgeMillis = 5_000L,
                )

            assertEquals(0, written)
            assertTrue(market.batchRequests.isEmpty())
            assertEquals(listOf(CACHED), market.trendRequests)
            assertEquals(listOf(StockTrend("09:30", 12.0)), cache.getByQuoteIds(listOf(CACHED)).single().trends)
        }

    @Test
    fun forceWithMaxQuoteAgeSkipsBothQuoteAndTrendsForFreshCompleteSnapshot() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository(listOf(snapshot(CACHED, lastUpdated = 99_000L)))
            val useCase = EnsureQuotesUseCase(market, cache, now = { 100_000L })

            val written =
                useCase(
                    listOf(CACHED),
                    force = true,
                    refreshTrends = true,
                    maxQuoteAgeMillis = 5_000L,
                )

            assertEquals(0, written)
            assertTrue(market.batchRequests.isEmpty())
            assertTrue(market.trendRequests.isEmpty())
        }

    private class FakeMarketRepository(
        private val batch: suspend (List<String>) -> List<StockQuote> = { ids -> ids.map(::quote) },
        private val trends: suspend (String) -> List<StockTrend> = { listOf(StockTrend("09:30", 12.0)) },
    ) : MarketRepository {
        val batchRequests = mutableListOf<List<String>>()
        val trendRequests = mutableListOf<String>()

        override suspend fun getQuote(secId: String): StockQuote = error("single quote should not be used")

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> {
            batchRequests += secIds
            return batch(secIds)
        }

        override suspend fun getTrends(secId: String): List<StockTrend> {
            trendRequests += secId
            return trends(secId)
        }

        override suspend fun search(query: String, count: Int): List<Asset> = error("unused")

        override suspend fun getKLines(
            secId: String,
            period: KLinePeriod,
            fqType: FqType,
            startDate: String,
            endDate: String,
        ): List<KLine> = error("unused")
    }

    private class FakeQuoteCacheRepository(
        private val cached: List<QuoteSnapshot> = emptyList(),
    ) : QuoteCacheRepository {
        private val written = mutableListOf<QuoteSnapshot>()

        override suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshot> =
            (cached + written).associateBy { it.quoteId }.values.filter { it.quoteId in quoteIds }

        override fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshot>> = flowOf(cached)

        override suspend fun upsert(snapshot: QuoteSnapshot) {
            written += snapshot
        }

        override suspend fun upsertAll(snapshots: List<QuoteSnapshot>) {
            written += snapshots
        }
    }

    private companion object {
        const val CACHED = "1.600519"
        const val NEW = "0.000858"

        fun snapshot(
            id: String,
            price: Double = 12.0,
            trends: List<StockTrend> = listOf(StockTrend("09:30", 12.0)),
            lastUpdated: Long = 42L,
        ) = QuoteSnapshot(
            quoteId = id,
            code = id.substringAfter('.'),
            name = id,
            quote = quote(id, price),
            trends = trends,
            lastUpdated = lastUpdated,
        )

        fun quote(
            id: String,
            price: Double = 12.0,
        ) = StockQuote(
            code = id.substringAfter('.'),
            market = id.substringBefore('.').toInt(),
            name = id,
            latestPrice = price,
            changePercent = 1.0,
            changeAmount = 0.1,
            volume = 0,
            turnover = 0.0,
            amplitude = 0.0,
            turnoverRate = 0.0,
            peDynamic = 0.0,
            pb = 0.0,
            high = 0.0,
            low = 0.0,
            open = 0.0,
            preClose = 11.9,
            totalMarketCap = 0.0,
            circulatingMarketCap = 0.0,
            industry = "",
        )
    }
}
