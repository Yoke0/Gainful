package com.yoke.gainful.domain.usecase.holding

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class GetHoldingsDisplayUseCaseTest {
    @Test
    fun resolvedAssetQuoteId_isCarriedIntoHoldingDisplay() =
        runTest {
            val assets = listOf(asset(quoteId = ""), asset(quoteId = "0.000001"))
            val cache = EmptyQuoteCacheRepository()
            val useCase =
                GetHoldingsDisplayUseCase(
                    transactionRepository = Transactions(),
                    assetRepository = Assets(assets),
                    quoteCacheRepository = cache,
                    ensureQuotes = EnsureQuotesUseCase(EmptyMarketRepository(), cache),
                )
            val holding = useCase().first().single()
            assertEquals("000001", holding.assetId)
            assertEquals("0.000001", holding.quoteId)
            assertEquals(600.0, holding.quantity)
        }

    @Test
    fun emitsHoldingBeforeMissingQuoteCompletes() =
        runTest {
            val pending = CompletableDeferred<StockQuote?>()
            val cache = EmptyQuoteCacheRepository()
            val useCase =
                GetHoldingsDisplayUseCase(
                    Transactions(),
                    Assets(listOf(asset("0.000001"))),
                    cache,
                    EnsureQuotesUseCase(EmptyMarketRepository { pending.await() }, cache),
                )

            val holding = withTimeout(100.milliseconds) { useCase().first().single() }
            assertEquals(600.0, holding.quantity)
            assertEquals(0.0, holding.currentPrice)
        }

    @Test
    fun awaitQuotesLoadsMissingQuoteBeforeFirstResult() =
        runTest {
            val started = CompletableDeferred<Unit>()
            val pending = CompletableDeferred<StockQuote?>()
            val cache = EmptyQuoteCacheRepository()
            val market =
                EmptyMarketRepository {
                    started.complete(Unit)
                    pending.await()
                }
            val useCase =
                GetHoldingsDisplayUseCase(
                    Transactions(),
                    Assets(listOf(asset("0.000001"))),
                    cache,
                    EnsureQuotesUseCase(market, cache),
                )
            val first = async { useCase(awaitQuotes = true).first().single() }
            started.await()

            assertFalse(first.isCompleted)
            pending.complete(snapshot().quote)
            val holding = first.await()
            assertEquals(12.0, holding.currentPrice)
            assertEquals(7200.0, holding.totalMarketValue)
            assertEquals(12.0, cache.getByQuoteIds(listOf("0.000001")).single().quote.latestPrice)
        }

    @Test
    fun preferredDuplicateAssetAlsoSuppliesObservedQuote() =
        runTest {
            val cache = EmptyQuoteCacheRepository(listOf(snapshot()))
            val useCase =
                GetHoldingsDisplayUseCase(
                    Transactions(),
                    Assets(listOf(asset(""), asset("0.000001"))),
                    cache,
                    EnsureQuotesUseCase(EmptyMarketRepository(), cache),
                )

            val holding = useCase().first().single()
            assertEquals("0.000001", holding.quoteId)
            assertEquals(12.0, holding.currentPrice)
        }

    @Test
    fun todayCashFlowsUseLocalTradeDateAndIgnorePastAndFutureDividends() =
        runTest {
            val today = localInstant("2026-12-09T10:00:00")
            val cache = EmptyQuoteCacheRepository(listOf(snapshot()))
            val useCase =
                GetHoldingsDisplayUseCase(
                    transactionRepository =
                        Transactions(
                            listOf(
                                tx(TransactionType.BUY, 100.0, 10.0, 1005.0, "2026-12-08T10:00:00"),
                                tx(TransactionType.DIVIDEND, amount = 30.0, date = "2026-12-08T11:00:00"),
                                tx(TransactionType.BUY, 20.0, 11.0, 223.0, "2026-12-09T00:00:00"),
                                tx(TransactionType.SELL, 50.0, 13.0, 647.0, "2026-12-09T09:00:00"),
                                tx(TransactionType.DIVIDEND, amount = 10.0, date = "2026-12-09T10:00:00"),
                                tx(TransactionType.DIVIDEND, amount = 100.0, date = "2026-12-10T00:00:00"),
                            ),
                        ),
                    assetRepository = Assets(listOf(asset("0.000001"))),
                    quoteCacheRepository = cache,
                    ensureQuotes = EnsureQuotesUseCase(EmptyMarketRepository(), cache),
                    now = { today },
                )

            val holding = useCase().first().single()
            assertEquals(70.0, holding.quantity)
            assertEquals(20.0, holding.todayBuyQuantity)
            assertEquals(50.0, holding.todaySellQuantity)
            assertEquals(223.0, holding.todayBuyAmount)
            assertEquals(647.0, holding.todaySellAmount)
            assertEquals(10.0, holding.todayDividendAmount)
            assertEquals(264.0, holding.dayPnl)
        }

    @Test
    fun awaitQuotesWithoutTrendsLoadsOnlyQuote() =
        runTest {
            val cache = EmptyQuoteCacheRepository()
            val market = EmptyMarketRepository { snapshot().quote }
            val useCase =
                GetHoldingsDisplayUseCase(
                    transactionRepository = Transactions(),
                    assetRepository = Assets(listOf(asset("0.000001"))),
                    quoteCacheRepository = cache,
                    ensureQuotes = EnsureQuotesUseCase(market, cache),
                )

            val holding = useCase(awaitQuotes = true, refreshTrends = false).first().single()

            assertEquals(12.0, holding.currentPrice)
            assertTrue(holding.trends.isEmpty())
        }

    private fun localInstant(date: String): Instant =
        LocalDateTime.parse(date).toInstant(TimeZoneContext.System.currentTimeZone(), TransitionHandler.USE_OFFSET_BEFORE)

    private fun tx(
        type: TransactionType,
        quantity: Double = 0.0,
        price: Double = 0.0,
        amount: Double,
        date: String,
    ) = Transaction(
        id = "$date-$type",
        assetId = "000001",
        type = type,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = localInstant(date).toEpochMilliseconds(),
        timestamp = 0L,
    )

    private fun snapshot() =
        QuoteSnapshot(
            quoteId = "0.000001",
            code = "000001",
            name = "Bank",
            quote =
                StockQuote(
                    code = "000001",
                    market = 0,
                    name = "Bank",
                    latestPrice = 12.0,
                    changePercent = 20.0,
                    changeAmount = 2.0,
                    volume = 0,
                    turnover = 0.0,
                    amplitude = 0.0,
                    turnoverRate = 0.0,
                    peDynamic = 0.0,
                    pb = 0.0,
                    high = 0.0,
                    low = 0.0,
                    open = 0.0,
                    preClose = 10.0,
                    totalMarketCap = 0.0,
                    circulatingMarketCap = 0.0,
                    industry = "",
                ),
            trends = emptyList(),
            lastUpdated = 1L,
        )

    private class Assets(private val assets: List<Asset>) : AssetRepository {
        override fun getAssets(): Flow<List<Asset>> = flowOf(assets)

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? = error("unused")

        override suspend fun searchAssets(keyword: String): List<Asset> = error("unused")

        override suspend fun insertAssets(assets: List<Asset>) = error("unused")

        override suspend fun insertAsset(asset: Asset) = error("unused")
    }

    private class EmptyQuoteCacheRepository(cached: List<QuoteSnapshot> = emptyList()) : QuoteCacheRepository {
        private val snapshots = MutableStateFlow(cached)

        override suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshot> =
            snapshots.value.filter { it.quoteId in quoteIds }

        override fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshot>> =
            snapshots.map { values -> values.filter { it.quoteId in quoteIds } }

        override suspend fun upsert(snapshot: QuoteSnapshot) {
            snapshots.value = snapshots.value.filterNot { it.quoteId == snapshot.quoteId } + snapshot
        }

        override suspend fun upsertAll(snapshots: List<QuoteSnapshot>) = error("unused")
    }

    private class EmptyMarketRepository(
        private val quote: suspend (String) -> StockQuote? = { null },
    ) : MarketRepository {
        override suspend fun getQuote(secId: String): StockQuote? = quote(secId)

        override suspend fun search(query: String, count: Int): List<Asset> = error("unused")

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> =
            secIds.mapNotNull { quote(it) }

        override suspend fun getTrends(secId: String): List<StockTrend> = error("unused")

        override suspend fun getKLines(
            secId: String,
            period: KLinePeriod,
            fqType: FqType,
            startDate: String,
            endDate: String,
        ): List<KLine> = error("unused")
    }

    private class Transactions(private val transactions: List<Transaction>? = null) : TransactionRepository {
        override fun getTransactions(): Flow<List<Transaction>> =
            flowOf(
                transactions ?: listOf(
                    Transaction(
                        id = "buy",
                        assetId = "000001",
                        type = TransactionType.BUY,
                        quantity = 600.0,
                        price = 10.0,
                        amount = 6000.0,
                        tradeDate = 0L,
                        timestamp = 0L,
                    ),
                ),
            )

        override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> = error("unused")

        override suspend fun getAllTransactions(): List<Transaction> = error("unused")

        override suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long): List<Transaction> = error("unused")

        override suspend fun getTransactionById(id: String): Transaction? = error("unused")

        override suspend fun insertTransaction(transaction: Transaction) = error("unused")

        override suspend fun insertTransactions(transactions: List<Transaction>) = error("unused")

        override suspend fun deleteTransaction(id: String) = error("unused")

        override suspend fun deleteByIds(ids: List<String>) = error("unused")

        override suspend fun mergeServerTransactions(transactions: List<Transaction>) = error("unused")

        override suspend fun updateServerUpdatedAt(id: String, updatedAt: Long) = error("unused")
    }

    private fun asset(quoteId: String) =
        Asset(
            innerCode = "000001",
            code = "000001",
            name = "Bank",
            pinYin = "",
            id = "000001",
            jys = "",
            classify = "",
            marketType = "",
            typeName = "",
            securityType = "",
            market = 0,
            typeUS = "",
            quoteId = quoteId,
            unifiedCode = "000001",
        )
}
