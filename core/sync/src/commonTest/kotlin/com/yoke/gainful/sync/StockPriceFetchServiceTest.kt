package com.yoke.gainful.sync

import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.WatchlistRepository
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.domain.usecase.quote.GetQuoteUniverseUseCase
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.model.WatchlistAddResult
import com.yoke.gainful.model.WatchlistEntry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StockPriceFetchServiceTest {
    @Test
    fun concurrentRefreshesShareOneBatch() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val market = FakeMarketRepository(gate)
            val cache = FakeQuoteCacheRepository()
            val service = service(market = market, cache = cache)

            val first = launch { service.fetchAllHoldings() }
            runCurrent()
            assertEquals(1, market.batchRequests.size)

            val second = launch { service.fetchAllHoldings() }
            runCurrent()
            assertEquals(1, market.batchRequests.size)

            gate.complete(Unit)
            runCurrent()
            first.join()
            second.join()

            assertEquals(1, market.batchRequests.size)
            assertEquals(listOf(listOf(ACTIVE_QUOTE_ID)), market.batchRequests)
            assertEquals(1, cache.snapshots.value.size)
            assertTrue(market.trendRequests.isEmpty())
        }

    @Test
    fun refreshAfterFreshnessGraceStartsNewBatch() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository()
            var now = 0L
            val service = service(market = market, cache = cache, now = { now })

            service.fetchAllHoldings()
            now += StockPriceFetchService.QUOTE_REFRESH_GRACE.inWholeMilliseconds + 1
            service.fetchAllHoldings()

            assertEquals(2, market.batchRequests.size)
            assertEquals(1, cache.snapshots.value.size)
        }

    @Test
    fun refreshPersistsLastQuoteRefreshAt() =
        runTest {
            val settings = FakeAppSettingsRepository()
            var now = 1_000L
            val service = service(market = FakeMarketRepository(), settings = settings, now = { now })

            service.fetchAllHoldings()
            assertEquals(1_000L, settings.lastQuoteRefreshAt)

            now = 2_000L
            service.fetchAllHoldings(force = true)
            assertEquals(2_000L, settings.lastQuoteRefreshAt)
        }

    @Test
    fun refreshReusesFreshQuoteCacheWrittenByAnotherCaller() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository(listOf(snapshot(ACTIVE_QUOTE_ID, lastUpdated = 0L)))
            val service = service(market = market, cache = cache, now = { 0L })

            service.fetchAllHoldings()

            assertTrue(market.batchRequests.isEmpty())
            assertTrue(market.trendRequests.isEmpty())
        }

    @Test
    fun manualForceRefreshBypassesFreshCacheAndRefreshesTrends() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository(listOf(snapshot(ACTIVE_QUOTE_ID, lastUpdated = 0L)))
            val service = service(market = market, cache = cache, now = { 0L })

            service.fetchAllHoldings(force = true)

            assertEquals(1, market.batchRequests.size)
            assertEquals(listOf(ACTIVE_QUOTE_ID), market.trendRequests)
        }

    @Test
    fun refreshUsesActiveUniverseAndIncludesWatchlistWithoutAssetRow() =
        runTest {
            val assets =
                listOf(
                    asset(innerCode = "inner-a", code = "600519", unifiedCode = "A", quoteId = ACTIVE_QUOTE_ID),
                    asset(innerCode = "stale", code = "999999", unifiedCode = "STALE", quoteId = "1.999999"),
                )
            val market = FakeMarketRepository()
            val service =
                service(
                    market = market,
                    assets = assets,
                    transactions = listOf(transaction("A")),
                    watchlist = listOf(WatchlistEntry("1.601318")),
                )

            service.fetchAllHoldings()

            assertEquals(listOf(listOf(ACTIVE_QUOTE_ID, "1.601318")), market.batchRequests)
        }

    @Test
    fun emptyUniverseDoesNotCallMarket() =
        runTest {
            val market = FakeMarketRepository()
            val service =
                service(
                    market = market,
                    assets = listOf(asset("inner-stale", "999999", "STALE", "1.999999")),
                    transactions = emptyList(),
                    watchlist = emptyList(),
                )

            service.fetchAllHoldings()

            assertTrue(market.batchRequests.isEmpty())
        }

    @Test
    fun firstRefreshSkipsTrendsAndWidgetDoesNotTriggerThem() =
        runTest {
            val market = FakeMarketRepository()
            val cache = FakeQuoteCacheRepository()
            val service = service(market = market, cache = cache)

            service.fetchAllHoldings()

            assertEquals(1, market.batchRequests.size)
            assertTrue(market.trendRequests.isEmpty())
            assertEquals(1, cache.snapshots.value.size)
        }

    @Test
    fun trendsRefreshAfterConfiguredInterval() =
        runTest {
            var now = 0L
            val market = FakeMarketRepository()
            val service = service(market = market, now = { now })

            service.fetchAllHoldings()
            assertTrue(market.trendRequests.isEmpty())

            now += StockPriceFetchService.TREND_REFRESH_INTERVAL.inWholeMilliseconds
            service.fetchAllHoldings()

            assertEquals(2, market.batchRequests.size)
            assertEquals(listOf(ACTIVE_QUOTE_ID), market.trendRequests)
        }

    private fun service(
        market: FakeMarketRepository,
        cache: FakeQuoteCacheRepository = FakeQuoteCacheRepository(),
        assets: List<Asset> = listOf(asset("inner-a", "600519", "A", ACTIVE_QUOTE_ID)),
        transactions: List<Transaction> = listOf(transaction("A")),
        watchlist: List<WatchlistEntry> = emptyList(),
        settings: FakeAppSettingsRepository = FakeAppSettingsRepository(),
        now: () -> Long = { 0L },
    ): StockPriceFetchService {
        val assetRepository = FakeAssetRepository(assets)
        val transactionRepository = FakeTransactionRepository(transactions)
        val watchlistRepository = FakeWatchlistRepository(watchlist)
        return StockPriceFetchService(
            quoteUniverse =
                GetQuoteUniverseUseCase(
                    transactionRepository = transactionRepository,
                    assetRepository = assetRepository,
                    watchlistRepository = watchlistRepository,
                ),
            ensureQuotes = EnsureQuotesUseCase(market, cache, now = now),
            assetRepository = assetRepository,
            quoteCacheRepository = cache,
            transactionRepository = transactionRepository,
            appSettingsRepository = settings,
            now = now,
        )
    }

    private class FakeAppSettingsRepository : AppSettingsRepository {
        override val appSettings = MutableStateFlow(AppSettings())
        var lastQuoteRefreshAt = 0L
            private set

        override suspend fun setRefreshMinutes(minutes: Int) = Unit

        override suspend fun setOpenTime(hour: Int, minute: Int) = Unit

        override suspend fun setCloseTime(hour: Int, minute: Int) = Unit

        override suspend fun setGainLossColorScheme(scheme: GainLossColorScheme) = Unit

        override suspend fun setLastExportAt(epochMillis: Long) = Unit

        override suspend fun setLastQuoteRefreshAt(epochMillis: Long) {
            lastQuoteRefreshAt = epochMillis
        }
    }

    private class FakeMarketRepository(
        private val gate: CompletableDeferred<Unit>? = null,
    ) : MarketRepository {
        val batchRequests = mutableListOf<List<String>>()
        val trendRequests = mutableListOf<String>()

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> {
            batchRequests += secIds
            gate?.await()
            return secIds.map(::quote)
        }

        override suspend fun getQuote(secId: String): StockQuote? = error("single quote should not be used")

        override suspend fun getTrends(secId: String): List<StockTrend> {
            trendRequests += secId
            return listOf(StockTrend("09:30", 12.0))
        }

        override suspend fun search(query: String, count: Int): List<Asset> = emptyList()

        override suspend fun getKLines(
            secId: String,
            period: KLinePeriod,
            fqType: FqType,
            startDate: String,
            endDate: String,
        ): List<KLine> = emptyList()
    }

    private class FakeQuoteCacheRepository(
        initial: List<QuoteSnapshot> = emptyList(),
    ) : QuoteCacheRepository {
        val snapshots = MutableStateFlow(initial)

        override suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshot> =
            snapshots.value.filter { it.quoteId in quoteIds }

        override fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshot>> =
            snapshots.map { values -> values.filter { it.quoteId in quoteIds } }

        override suspend fun upsert(snapshot: QuoteSnapshot) {
            snapshots.value = snapshots.value.filterNot { it.quoteId == snapshot.quoteId } + snapshot
        }

        override suspend fun upsertAll(snapshots: List<QuoteSnapshot>) {
            this.snapshots.value =
                (this.snapshots.value.filterNot { current -> snapshots.any { it.quoteId == current.quoteId } } + snapshots)
        }
    }

    private class FakeAssetRepository(
        private val assets: List<Asset>,
    ) : AssetRepository {
        override fun getAssets(): Flow<List<Asset>> = flowOf(assets)

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? = null

        override suspend fun searchAssets(keyword: String): List<Asset> = emptyList()

        override suspend fun insertAssets(assets: List<Asset>) = Unit

        override suspend fun insertAsset(asset: Asset) = Unit
    }

    private class FakeTransactionRepository(
        private val transactions: List<Transaction>,
    ) : TransactionRepository {
        override fun getTransactions(): Flow<List<Transaction>> = flowOf(transactions)

        override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> = flowOf(emptyList())

        override suspend fun getAllTransactions(): List<Transaction> = transactions

        override suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long): List<Transaction> = emptyList()

        override suspend fun getTransactionById(id: String): Transaction? = null

        override suspend fun insertTransaction(transaction: Transaction) = Unit

        override suspend fun insertTransactions(transactions: List<Transaction>) = Unit

        override suspend fun deleteTransaction(id: String) = Unit

        override suspend fun deleteByIds(ids: List<String>) = Unit

        override suspend fun mergeServerTransactions(transactions: List<Transaction>) = Unit

        override suspend fun updateServerUpdatedAt(id: String, updatedAt: Long) = Unit
    }

    private class FakeWatchlistRepository(
        private val watchlistEntries: List<WatchlistEntry>,
    ) : WatchlistRepository {
        override val entries: Flow<List<WatchlistEntry>> = flowOf(watchlistEntries)

        override suspend fun add(quoteId: String): WatchlistAddResult = error("unused")

        override suspend fun remove(quoteId: String) = error("unused")

        override suspend fun setOrder(quoteIds: List<String>) = error("unused")
    }

    private companion object {
        const val ACTIVE_QUOTE_ID = "1.600519"

        fun asset(
            innerCode: String,
            code: String,
            unifiedCode: String,
            quoteId: String,
        ) = Asset(
            innerCode = innerCode,
            code = code,
            name = code,
            pinYin = "",
            id = innerCode,
            jys = "",
            classify = "",
            marketType = "",
            typeName = "",
            securityType = "",
            market = 1,
            typeUS = "",
            quoteId = quoteId,
            unifiedCode = unifiedCode,
        )

        fun transaction(assetId: String) =
            Transaction(
                id = "tx-$assetId",
                assetId = assetId,
                type = TransactionType.BUY,
                quantity = 100.0,
                price = 10.0,
                amount = 1000.0,
                tradeDate = 1L,
                timestamp = 1L,
            )

        fun quote(id: String) =
            StockQuote(
                code = id.substringAfter('.'),
                market = id.substringBefore('.').toInt(),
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

        fun snapshot(
            id: String,
            lastUpdated: Long,
        ) = QuoteSnapshot(
            quoteId = id,
            code = id.substringAfter('.'),
            name = id,
            quote = quote(id),
            trends = listOf(StockTrend("09:30", 12.0)),
            lastUpdated = lastUpdated,
        )
    }
}
