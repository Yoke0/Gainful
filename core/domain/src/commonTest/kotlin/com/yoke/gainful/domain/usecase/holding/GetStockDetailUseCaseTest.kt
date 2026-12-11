package com.yoke.gainful.domain.usecase.holding

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.ChartPeriod
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.StockPositionStatus
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class GetStockDetailUseCaseTest {
    private val timeZone = TimeZone.of("Asia/Shanghai")

    @Test
    fun holdingSummaryIncludesDilutedCostAndTodayFlows() =
        runTest {
            val useCase =
                useCase(
                    transactions =
                        listOf(
                            tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0, date = at(2024, 1, 2)),
                            tx(TransactionType.BUY, quantity = 100.0, price = 20.0, amount = 2000.0, date = at(2024, 1, 3)),
                            tx(TransactionType.DIVIDEND, amount = 100.0, date = at(2024, 1, 4)),
                            tx(TransactionType.SELL, quantity = 50.0, price = 30.0, amount = 1500.0, date = at(2024, 1, 5)),
                        ),
                )

            val position = useCase("600519").position

            assertEquals(StockPositionStatus.HOLDING, position.status)
            assertEquals(150.0, position.quantity)
            assertEquals(200.0, position.boughtQuantity)
            assertEquals(50.0, position.soldQuantity)
            assertEquals(15.0, position.buyAveragePrice)
            assertEquals(3000.0, position.totalBuys)
            assertEquals(1500.0, position.totalSells)
            assertEquals(100.0, position.totalDividends)
            assertEquals(1400.0 / 150.0, position.averageCost, 1e-9)
            assertEquals(-1400.0, position.realizedGain)
            assertEquals(30.0, position.lastSellPrice)
            assertEquals(at(2024, 1, 5), position.lastSellDate)
            assertEquals(50.0, position.todaySellQuantity)
            assertEquals(1500.0, position.todaySellAmount)
            assertEquals(0.0, position.todayBuyQuantity)
        }

    @Test
    fun closedPositionExposesRealizedGainAndBuyAverage() =
        runTest {
            val useCase =
                useCase(
                    transactions =
                        listOf(
                            tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0, date = at(2024, 1, 2)),
                            tx(TransactionType.BUY, quantity = 100.0, price = 20.0, amount = 2000.0, date = at(2024, 1, 3)),
                            tx(TransactionType.DIVIDEND, amount = 50.0, date = at(2024, 1, 4)),
                            tx(TransactionType.SELL, quantity = 200.0, price = 25.0, amount = 5000.0, date = at(2024, 1, 5)),
                        ),
                )

            val position = useCase("600519").position

            assertEquals(StockPositionStatus.CLOSED, position.status)
            assertEquals(0.0, position.quantity)
            assertEquals(15.0, position.buyAveragePrice)
            assertEquals(2050.0, position.realizedGain)
            assertEquals(2050.0 / 3000.0 * 100.0, position.realizedGainPercent, 1e-9)
            assertEquals(25.0, position.lastSellPrice)
            assertEquals(200.0, position.soldQuantity)
        }

    @Test
    fun noTransactionsIsNone() =
        runTest {
            val position = useCase(transactions = emptyList())("600519").position

            assertEquals(StockPositionStatus.NONE, position.status)
            assertEquals(0.0, position.quantity)
            assertEquals(0.0, position.realizedGain)
        }

    @Test
    fun requestsRawKLinesForEveryPeriod() =
        runTest {
            val market = Market()
            val useCase = useCase(transactions = emptyList(), market = market)

            useCase("600519")
            useCase.fetchKLines("1.600519", ChartPeriod.DAILY)
            useCase.fetchKLines("1.600519", ChartPeriod.WEEKLY)
            useCase.fetchKLines("1.600519", ChartPeriod.MONTHLY)
            useCase.fetchKLines("1.600519", ChartPeriod.MIN_5)

            assertEquals(
                listOf(KLinePeriod.DAILY, KLinePeriod.DAILY, KLinePeriod.WEEKLY, KLinePeriod.MONTHLY, KLinePeriod.MIN_5),
                market.requestedPeriods,
            )
            assertEquals(List(5) { FqType.NONE }, market.requestedFqTypes)
        }

    @Test
    fun returnsTransactionsNewestFirst() =
        runTest {
            val older = tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0, date = at(2024, 1, 2))
            val newer = tx(TransactionType.SELL, quantity = 100.0, price = 20.0, amount = 2000.0, date = at(2024, 1, 5))

            val result = useCase(transactions = listOf(older, newer))("600519")

            assertEquals(listOf(newer.id, older.id), result.transactions.map { it.id })
        }

    @Test
    fun fallsBackToCachedQuoteWhenNetworkFails() =
        runTest {
            val cachedQuote = quote()
            val useCase =
                GetStockDetailUseCase(
                    assetRepository = Assets(listOf(asset())),
                    marketRepository = Market(fail = true),
                    transactionRepository = Transactions(emptyList()),
                    quoteCacheRepository =
                        QuoteCache(
                            QuoteSnapshot(
                                quoteId = "1.600519",
                                code = "600519",
                                name = "贵州茅台",
                                quote = cachedQuote,
                                trends = emptyList(),
                                lastUpdated = 1L,
                            ),
                        ),
                    now = { Instant.parse("2024-01-05T04:00:00Z") },
                    timeZone = timeZone,
                )

            val result = useCase("600519")

            assertEquals(cachedQuote, result.quote)
            assertTrue(result.kLines.isEmpty())
        }

    @Test
    fun liquidationUsesTradeDateBeforeCreationTimestamp() =
        runTest {
            val buy = tx(TransactionType.BUY, quantity = 100.0, amount = 1000.0, date = at(2024, 1, 2))
            val latestSell = tx(TransactionType.SELL, quantity = 50.0, price = 30.0, amount = 1500.0, date = at(2024, 1, 5))
            val backfilledSell =
                tx(TransactionType.SELL, quantity = 50.0, price = 20.0, amount = 1000.0, date = at(2024, 1, 3))
                    .copy(timestamp = at(2024, 1, 6))

            val position = useCase(transactions = listOf(buy, latestSell, backfilledSell))("600519").position

            assertEquals(StockPositionStatus.CLOSED, position.status)
            assertEquals(latestSell.tradeDate, position.lastSellDate)
            assertEquals(latestSell.price, position.lastSellPrice)
        }

    @Test
    fun liquidationBreaksEqualTradeDateTiesByCreationTimestamp() =
        runTest {
            val firstSell = tx(TransactionType.SELL, quantity = 50.0, price = 20.0, amount = 1000.0, date = at(2024, 1, 5))
            val lastSell = firstSell.copy(id = "last-sell", price = 30.0, timestamp = at(2024, 1, 6))

            val buy = tx(TransactionType.BUY, quantity = 100.0, amount = 1000.0, date = at(2024, 1, 2))
            val position = useCase(transactions = listOf(lastSell, buy, firstSell))("600519").position

            assertEquals(lastSell.price, position.lastSellPrice)
        }

    @Test
    fun unusableNetworkPricesFallBackToValidCache() =
        runTest {
            val cachedQuote = quote()
            for (price in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
                val result =
                    useCase(
                        market = Market(networkQuote = quote().copy(latestPrice = price)),
                        cache = QuoteCache(snapshot(cachedQuote)),
                    )("600519")

                assertEquals(cachedQuote, result.quote)
            }
        }

    @Test
    fun unusableCachedPricesAreNotReturned() =
        runTest {
            for (price in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
                val result = useCase(cache = QuoteCache(snapshot(quote().copy(latestPrice = price))))("600519")

                assertNull(result.quote)
            }
        }

    @Test
    fun validNetworkQuoteDoesNotReadCache() =
        runTest {
            val networkQuote = quote()
            val cache = QuoteCache(failure = IllegalStateException("cache must not be read"))

            val result = useCase(market = Market(networkQuote = networkQuote), cache = cache)("600519")

            assertEquals(networkQuote, result.quote)
            assertTrue(cache.requestedQuoteIds.isEmpty())
        }

    @Test
    fun blankQuoteIdsSkipMarketAndCacheRequests() =
        runTest {
            val market = Market()
            val cache = QuoteCache()
            val useCase = useCase(market = market, cache = cache, assets = listOf(asset().copy(quoteId = " ")))

            val result = useCase("600519")
            val kLines = useCase.fetchKLines(" ", ChartPeriod.WEEKLY)

            assertNull(result.quoteId)
            assertNull(result.quote)
            assertTrue(result.kLines.isEmpty())
            assertTrue(kLines.isEmpty())
            assertTrue(market.requestedQuoteIds.isEmpty())
            assertTrue(market.requestedPeriods.isEmpty())
            assertTrue(cache.requestedQuoteIds.isEmpty())
        }

    @Test
    fun quoteCancellationPropagatesWithoutCacheFallback() =
        runTest {
            val cancellation = CancellationException("quote canceled")
            val cache = QuoteCache(snapshot(quote()))
            val market = Market(quoteFailure = cancellation)

            val thrown = assertFailsWith<CancellationException> { useCase(market = market, cache = cache)("600519") }

            assertEquals(cancellation, thrown)
            assertTrue(cache.requestedQuoteIds.isEmpty())
            assertTrue(market.requestedPeriods.isEmpty())
        }

    @Test
    fun cacheCancellationPropagates() =
        runTest {
            val cancellation = CancellationException("cache canceled")
            val market = Market()

            val thrown =
                assertFailsWith<CancellationException> {
                    useCase(market = market, cache = QuoteCache(failure = cancellation))("600519")
                }

            assertEquals(cancellation, thrown)
            assertTrue(market.requestedPeriods.isEmpty())
        }

    @Test
    fun initialKLineCancellationPropagates() =
        runTest {
            val cancellation = CancellationException("initial chart canceled")

            val thrown =
                assertFailsWith<CancellationException> {
                    useCase(market = Market(kLineFailure = cancellation))("600519")
                }

            assertEquals(cancellation, thrown)
        }

    @Test
    fun periodKLineCancellationPropagates() =
        runTest {
            val cancellation = CancellationException("period chart canceled")

            val thrown =
                assertFailsWith<CancellationException> {
                    useCase(market = Market(kLineFailure = cancellation)).fetchKLines("1.600519", ChartPeriod.WEEKLY)
                }

            assertEquals(cancellation, thrown)
        }

    private fun snapshot(quote: StockQuote): QuoteSnapshot =
        QuoteSnapshot(
            quoteId = "1.600519",
            code = quote.code,
            name = quote.name,
            quote = quote,
            trends = emptyList(),
            lastUpdated = 1L,
        )

    private fun useCase(
        transactions: List<Transaction> = emptyList(),
        market: Market = Market(),
        cache: QuoteCache = QuoteCache(),
        assets: List<Asset> = listOf(asset()),
    ): GetStockDetailUseCase =
        GetStockDetailUseCase(
            assetRepository = Assets(assets),
            marketRepository = market,
            transactionRepository = Transactions(transactions),
            quoteCacheRepository = cache,
            now = { Instant.parse("2024-01-05T04:00:00Z") },
            timeZone = timeZone,
        )

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 10,
    ): Long = LocalDateTime(year, month, day, hour, 0).toInstant(timeZone).toEpochMilliseconds()

    private fun tx(
        type: TransactionType,
        quantity: Double = 0.0,
        price: Double = 0.0,
        amount: Double = 0.0,
        date: Long,
    ): Transaction =
        Transaction(
            id = "$type-$date-$quantity",
            assetId = "600519",
            type = type,
            quantity = quantity,
            price = price,
            amount = amount,
            tradeDate = date,
            timestamp = date,
        )

    private fun asset(): Asset =
        Asset(
            innerCode = "600519",
            code = "600519",
            name = "贵州茅台",
            pinYin = "GZMT",
            id = "600519",
            jys = "",
            classify = "",
            marketType = "",
            typeName = "",
            securityType = "",
            market = 1,
            typeUS = "",
            quoteId = "1.600519",
            unifiedCode = "600519",
        )

    private class Assets(private val assets: List<Asset>) : AssetRepository {
        override fun getAssets(): Flow<List<Asset>> = flowOf(assets)

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? = error("unused")

        override suspend fun searchAssets(keyword: String): List<Asset> = error("unused")

        override suspend fun insertAssets(assets: List<Asset>) = error("unused")

        override suspend fun insertAsset(asset: Asset) = error("unused")
    }

    private class Transactions(private val transactions: List<Transaction>) : TransactionRepository {
        override fun getTransactions(): Flow<List<Transaction>> = flowOf(transactions)

        override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> = error("unused")

        override suspend fun getAllTransactions(): List<Transaction> = error("unused")

        override suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long): List<Transaction> = error("unused")

        override suspend fun getTransactionById(id: String): Transaction? = error("unused")

        override suspend fun insertTransaction(transaction: Transaction) = error("unused")

        override suspend fun insertTransactions(transactions: List<Transaction>) = error("unused")

        override suspend fun deleteTransaction(id: String) = error("unused")

        override suspend fun deleteByIds(ids: List<String>) = error("unused")

        override suspend fun mergeServerTransactions(transactions: List<Transaction>) = error("unused")

        override suspend fun updateId(oldId: String, newId: String) = error("unused")
    }

    private class Market(
        private val fail: Boolean = false,
        private val networkQuote: StockQuote? = null,
        private val quoteFailure: Exception? = null,
        private val kLineFailure: Exception? = null,
    ) : MarketRepository {
        val requestedQuoteIds = mutableListOf<String>()
        val requestedPeriods = mutableListOf<KLinePeriod>()
        val requestedFqTypes = mutableListOf<FqType>()

        override suspend fun getQuote(secId: String): StockQuote? {
            requestedQuoteIds += secId
            quoteFailure?.let { throw it }
            if (fail) error("network unavailable")
            return networkQuote
        }

        override suspend fun search(query: String, count: Int): List<Asset> = error("unused")

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> = error("unused")

        override suspend fun getTrends(secId: String): List<StockTrend> = error("unused")

        override suspend fun getKLines(
            secId: String,
            period: KLinePeriod,
            fqType: FqType,
            startDate: String,
            endDate: String,
        ): List<KLine> {
            kLineFailure?.let { throw it }
            if (fail) error("network unavailable")
            requestedPeriods += period
            requestedFqTypes += fqType
            return emptyList()
        }
    }

    private class QuoteCache(
        private val snapshot: QuoteSnapshot? = null,
        private val failure: Exception? = null,
    ) : QuoteCacheRepository {
        val requestedQuoteIds = mutableListOf<String>()

        override suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshot> {
            requestedQuoteIds += quoteIds
            failure?.let { throw it }
            return listOfNotNull(snapshot).filter { it.quoteId in quoteIds }
        }

        override fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshot>> =
            flowOf(listOfNotNull(snapshot).filter { it.quoteId in quoteIds })

        override suspend fun upsert(snapshot: QuoteSnapshot) = error("unused")

        override suspend fun upsertAll(snapshots: List<QuoteSnapshot>) = error("unused")
    }

    private fun quote(): StockQuote =
        StockQuote(
            code = "600519",
            market = 1,
            name = "贵州茅台",
            latestPrice = 1500.0,
            changePercent = 1.0,
            changeAmount = 15.0,
            volume = 1000,
            turnover = 1_000_000.0,
            amplitude = 2.0,
            turnoverRate = 0.5,
            peDynamic = 0.0,
            pb = 7.0,
            high = 1510.0,
            low = 1480.0,
            open = 1490.0,
            preClose = 1485.0,
            totalMarketCap = 1_800_000_000_000.0,
            circulatingMarketCap = 1_800_000_000_000.0,
            industry = "",
        )
}
