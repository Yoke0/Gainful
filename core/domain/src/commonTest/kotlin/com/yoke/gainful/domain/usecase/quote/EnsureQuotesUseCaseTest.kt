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
            val cache = FakeQuoteCacheRepository(listOf(snapshot("cached")))

            EnsureQuotesUseCase(market, cache)(listOf("cached", "new", "new", " "))

            assertEquals(listOf("new"), market.quoteRequests)
            assertEquals(listOf("new"), market.trendRequests)
            assertEquals(listOf("new"), cache.written.map { it.quoteId })
        }

    @Test
    fun invoke_cachesQuoteWhenOptionalTrendsFail() =
        runTest {
            val market = FakeMarketRepository(trends = { error("trends unavailable") })
            val cache = FakeQuoteCacheRepository()

            EnsureQuotesUseCase(market, cache)(listOf("new"))

            assertEquals("new", cache.written.single().quoteId)
            assertEquals(12.0, cache.written.single().quote.latestPrice)
            assertTrue(cache.written.single().trends.isEmpty())
        }

    @Test
    fun invoke_recoversTrendsForQuoteOnlyCachedSnapshot() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository(listOf(snapshot("cached").copy(trends = emptyList())))

            val written = EnsureQuotesUseCase(market, cache)(listOf("cached"))

            assertEquals(1, written)
            assertEquals(listOf("cached"), market.quoteRequests)
            assertEquals(listOf("cached"), market.trendRequests)
            assertEquals(listOf(StockTrend("09:30", 12.0)), cache.getByQuoteIds(listOf("cached")).single().trends)
        }

    @Test
    fun invoke_preservesUsableQuoteWhenMissingTrendsFetchFails() =
        runTest {
            val market = FakeMarketRepository(trends = { error("trends unavailable") })
            val cache = FakeQuoteCacheRepository(listOf(snapshot("cached").copy(trends = emptyList())))

            val written = EnsureQuotesUseCase(market, cache)(listOf("cached"))

            assertEquals(1, written)
            assertEquals(listOf("cached"), market.quoteRequests)
            assertEquals(listOf("cached"), market.trendRequests)
            val result = cache.getByQuoteIds(listOf("cached")).single()
            assertEquals(12.0, result.quote.latestPrice)
            assertTrue(result.trends.isEmpty())
        }

    @Test
    fun invoke_retainsQuoteOnlySnapshotWhenQuoteRefreshFails() =
        runTest {
            val market = FakeMarketRepository(quote = { error("quote unavailable") })
            val original = snapshot("cached").copy(trends = emptyList())
            val cache = FakeQuoteCacheRepository(listOf(original))

            val written = EnsureQuotesUseCase(market, cache)(listOf("cached"))

            assertEquals(0, written)
            assertEquals(original, cache.getByQuoteIds(listOf("cached")).single())
            assertTrue(cache.written.isEmpty())
        }

    @Test
    fun invoke_isolatesFailedAndMissingQuotes() =
        runTest {
            val market =
                FakeMarketRepository(quote = { id ->
                    when (id) {
                        "failed" -> error("quote unavailable")
                        "missing" -> null
                        else -> stockQuote(id)
                    }
                })
            val cache = FakeQuoteCacheRepository()

            EnsureQuotesUseCase(market, cache)(listOf("failed", "missing", "good"))

            assertEquals(listOf("good"), cache.written.map { it.quoteId })
        }

    @Test
    fun invoke_propagatesQuoteCancellation() =
        runTest {
            val market = FakeMarketRepository(quote = { throw CancellationException("cancelled") })
            val cache = FakeQuoteCacheRepository()

            assertFailsWith<CancellationException> {
                EnsureQuotesUseCase(market, cache)(listOf("new"))
            }
            assertTrue(cache.written.isEmpty())
        }

    @Test
    fun invoke_propagatesTrendsCancellation() =
        runTest {
            val market = FakeMarketRepository(trends = { throw CancellationException("cancelled") })
            val cache = FakeQuoteCacheRepository()

            assertFailsWith<CancellationException> {
                EnsureQuotesUseCase(market, cache)(listOf("new"))
            }
            assertTrue(cache.written.isEmpty())
        }

    @Test
    fun invoke_propagatesCacheWriteCancellation() =
        runTest {
            val cache = FakeQuoteCacheRepository(writeFailure = CancellationException("cancelled"))

            assertFailsWith<CancellationException> {
                EnsureQuotesUseCase(FakeMarketRepository(), cache)(listOf("new"))
            }
        }

    @Test
    fun force_refetchesCachedIdsAndReturnsWrittenCount() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository(listOf(snapshot("cached")))

            val written = EnsureQuotesUseCase(market, cache)(listOf("cached"), force = true)

            assertEquals(1, written)
            assertEquals(listOf("cached"), market.quoteRequests)
            assertEquals(listOf("cached"), cache.written.map { it.quoteId })
        }

    @Test
    fun returnsOnlySuccessfullyWrittenCount() =
        runTest {
            val market =
                FakeMarketRepository(quote = { id ->
                    if (id == "missing") null else stockQuote(id)
                })
            val cache = FakeQuoteCacheRepository()

            val written = EnsureQuotesUseCase(market, cache)(listOf("good", "missing"))

            assertEquals(1, written)
            assertEquals(listOf("good"), cache.written.map { it.quoteId })
        }

    @Test
    fun forcedRefreshWaitsForInitialLoadAndRemainsTheFinalSnapshot() =
        runTest {
            val initialQuoteStarted = CompletableDeferred<Unit>()
            val releaseInitialQuote = CompletableDeferred<Unit>()
            var requests = 0
            val market =
                FakeMarketRepository(quote = { id ->
                    requests++
                    if (requests == 1) {
                        initialQuoteStarted.complete(Unit)
                        releaseInitialQuote.await()
                        stockQuote(id).copy(latestPrice = 10.0)
                    } else {
                        stockQuote(id).copy(latestPrice = 20.0)
                    }
                })
            val cache = FakeQuoteCacheRepository()
            val useCase = EnsureQuotesUseCase(market, cache)
            val initial = async { useCase(listOf("q")) }
            initialQuoteStarted.await()
            val forced = async { useCase(listOf("q"), force = true) }
            runCurrent()

            assertEquals(1, requests)
            assertTrue(cache.written.isEmpty())
            releaseInitialQuote.complete(Unit)
            assertEquals(1, initial.await())
            assertEquals(1, forced.await())
            assertEquals(listOf(10.0, 20.0), cache.written.map { it.quote.latestPrice })
            assertEquals(20.0, cache.getByQuoteIds(listOf("q")).single().quote.latestPrice)
        }

    @Test
    fun concurrentInitialLoadsRecheckCacheAfterWaiting() =
        runTest {
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val market =
                FakeMarketRepository(quote = { id ->
                    started.complete(Unit)
                    release.await()
                    stockQuote(id)
                })
            val cache = FakeQuoteCacheRepository()
            val useCase = EnsureQuotesUseCase(market, cache)
            val first = async { useCase(listOf("q")) }
            started.await()
            val second = async { useCase(listOf("q")) }
            release.complete(Unit)

            assertEquals(1, first.await())
            assertEquals(0, second.await())
            assertEquals(listOf("q"), market.quoteRequests)
        }

    @Test
    fun cancellationReleasesBatchLockForSubsequentRefresh() =
        runTest {
            var requests = 0
            val market =
                FakeMarketRepository(quote = { id ->
                    requests++
                    if (requests == 1) throw CancellationException("cancelled")
                    stockQuote(id)
                })
            val useCase = EnsureQuotesUseCase(market, FakeQuoteCacheRepository())

            assertFailsWith<CancellationException> { useCase(listOf("q")) }
            assertEquals(1, useCase(listOf("q"), force = true))
        }

    private class FakeMarketRepository(
        private val quote: suspend (String) -> StockQuote? = { stockQuote(it) },
        private val trends: (String) -> List<StockTrend> = { listOf(StockTrend("09:30", 12.0)) },
    ) : MarketRepository {
        val quoteRequests = mutableListOf<String>()
        val trendRequests = mutableListOf<String>()

        override suspend fun getQuote(secId: String): StockQuote? {
            quoteRequests += secId
            return quote(secId)
        }

        override suspend fun getTrends(secId: String): List<StockTrend> {
            trendRequests += secId
            return trends(secId)
        }

        override suspend fun search(query: String, count: Int): List<Asset> = error("unused")

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> = error("unused")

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
        private val writeFailure: Exception? = null,
    ) : QuoteCacheRepository {
        val written = mutableListOf<QuoteSnapshot>()

        override suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshot> =
            (cached + written).associateBy { it.quoteId }.values.filter { it.quoteId in quoteIds }

        override fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshot>> = flowOf(cached)

        override suspend fun upsert(snapshot: QuoteSnapshot) {
            writeFailure?.let { throw it }
            written += snapshot
        }

        override suspend fun upsertAll(snapshots: List<QuoteSnapshot>) = error("unused")
    }

    companion object {
        private fun snapshot(id: String) =
            QuoteSnapshot(
                quoteId = id,
                code = id,
                name = id,
                quote = stockQuote(id),
                trends = listOf(StockTrend("09:30", 12.0)),
                lastUpdated = 42L,
            )

        private fun stockQuote(id: String) =
            StockQuote(
                code = id,
                market = 1,
                name = id,
                latestPrice = 12.0,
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
