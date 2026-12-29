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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class GetClosedPositionsUseCaseTest {
    @Test
    fun computesQuantityAverageCostAndLastSell() =
        runTest {
            val useCase =
                useCase(
                    transactions =
                        listOf(
                            tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0, date = 1),
                            tx(TransactionType.BUY, quantity = 100.0, price = 20.0, amount = 2000.0, date = 2),
                            tx(TransactionType.SELL, quantity = 200.0, price = 15.0, amount = 3000.0, date = 3),
                            tx(TransactionType.DIVIDEND, amount = 50.0, date = 4),
                        ),
                )

            val position = useCase().first().single()

            assertEquals(200.0, position.quantity)
            assertEquals(15.0, position.averageCost)
            assertEquals(15.0, position.lastSellPrice)
            assertEquals(3L, position.lastSellDate)
            assertEquals(50.0, position.realizedGain)
            assertEquals(50.0 / 3000.0 * 100.0, position.realizedGainPercent, 1e-9)
        }

    @Test
    fun aggregatesCompletedCyclesAndEmbeddedFeesWithoutDoubleCounting() =
        runTest {
            val position =
                useCase(
                    transactions =
                        listOf(
                            tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1005.0, date = 1),
                            tx(TransactionType.SELL, quantity = 100.0, price = 12.0, amount = 1195.0, date = 2),
                            tx(TransactionType.BUY, quantity = 50.0, price = 20.0, amount = 1003.0, date = 3),
                            tx(TransactionType.DIVIDEND, amount = 10.0, date = 4),
                            tx(TransactionType.SELL, quantity = 50.0, price = 18.0, amount = 897.0, date = 5),
                        ),
                )().first().single()

            assertEquals(150.0, position.quantity)
            assertEquals(2008.0 / 150.0, position.averageCost, 1e-9)
            assertEquals(2008.0, position.totalBuys)
            assertEquals(2092.0, position.totalSells)
            assertEquals(10.0, position.totalDividends)
            assertEquals(94.0, position.realizedGain)
            assertEquals(18.0, position.lastSellPrice)
            assertEquals(5L, position.lastSellDate)
        }

    @Test
    fun excludesAssetReopenedAfterACompletedCycle() =
        runTest {
            val positions =
                useCase(
                    transactions =
                        listOf(
                            tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0, date = 1),
                            tx(TransactionType.SELL, quantity = 100.0, price = 12.0, amount = 1200.0, date = 2),
                            tx(TransactionType.BUY, quantity = 50.0, price = 20.0, amount = 1000.0, date = 3),
                        ),
                )().first()

            assertTrue(positions.isEmpty())
        }

    @Test
    fun mergesCachedQuoteIntoClosedPosition() =
        runTest {
            val snapshot =
                QuoteSnapshot(
                    quoteId = "q",
                    code = "a",
                    name = "A",
                    quote = stockQuote(currentPrice = 18.0),
                    trends = listOf(StockTrend("09:30", 17.5), StockTrend("10:00", 18.0)),
                    lastUpdated = 1L,
                )
            val useCase =
                useCase(
                    transactions =
                        listOf(
                            tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0, date = 1),
                            tx(TransactionType.SELL, quantity = 100.0, price = 15.0, amount = 1500.0, date = 2),
                        ),
                    cached = listOf(snapshot),
                )

            val position = useCase().first().single()

            assertTrue(position.hasQuote)
            assertEquals(18.0, position.currentPrice)
            assertEquals(17.0, position.preClose)
            assertEquals(1.0, position.changeAmount)
            assertEquals(2, position.trends.size)
        }

    @Test
    fun excludesOpenPositions() =
        runTest {
            val useCase =
                useCase(
                    transactions =
                        listOf(
                            tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0, date = 1),
                        ),
                )

            assertTrue(useCase().first().isEmpty())
        }

    @Test
    fun lastSellIsChosenByTradeDateNotInsertionOrder() =
        runTest {
            val useCase =
                useCase(
                    transactions =
                        listOf(
                            tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0, date = 1),
                            tx(TransactionType.SELL, quantity = 50.0, price = 11.0, amount = 550.0, date = 5),
                            tx(TransactionType.SELL, quantity = 50.0, price = 12.0, amount = 600.0, date = 2),
                        ),
                )

            val position = useCase().first().single()

            assertEquals(11.0, position.lastSellPrice)
            assertEquals(5L, position.lastSellDate)
            assertEquals(100.0, position.quantity)
        }

    @Test
    fun withoutQuoteKeepsZeroQuoteFields() =
        runTest {
            val useCase =
                useCase(
                    transactions =
                        listOf(
                            tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0, date = 1),
                            tx(TransactionType.SELL, quantity = 100.0, price = 15.0, amount = 1500.0, date = 2),
                        ),
                )

            val position = useCase().first().single()

            assertFalse(position.hasQuote)
            assertEquals(0.0, position.currentPrice)
            assertTrue(position.trends.isEmpty())
        }

    @Test
    fun emitsHistoricalPositionWhileMissingQuoteIsStillLoading() =
        runTest {
            val pendingQuote = CompletableDeferred<StockQuote?>()
            val useCase =
                useCase(
                    transactions =
                        listOf(
                            tx(TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0, date = 1),
                            tx(TransactionType.SELL, quantity = 100.0, price = 15.0, amount = 1500.0, date = 2),
                        ),
                    market = FakeMarketRepository { pendingQuote.await() },
                )

            val position = withTimeout(100.milliseconds) { useCase().first().single() }

            assertEquals(500.0, position.realizedGain)
            assertFalse(position.hasQuote)
            assertFalse(pendingQuote.isCompleted)
        }

    private fun useCase(
        transactions: List<Transaction>,
        cached: List<QuoteSnapshot> = emptyList(),
        market: MarketRepository = FakeMarketRepository(),
    ): GetClosedPositionsUseCase {
        val cache = FakeQuoteCacheRepository(cached)
        return GetClosedPositionsUseCase(
            transactionRepository = FakeTransactionRepository(transactions),
            assetRepository = FakeAssetRepository(listOf(asset())),
            quoteCacheRepository = cache,
            ensureQuotes = EnsureQuotesUseCase(market, cache),
        )
    }

    private fun tx(
        type: TransactionType,
        quantity: Double = 0.0,
        price: Double = 0.0,
        amount: Double = 0.0,
        date: Long,
    ) = Transaction(
        id = "t-$date-$type",
        assetId = "a",
        type = type,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = date,
        timestamp = date,
    )

    private fun asset() =
        Asset(
            innerCode = "a",
            code = "a",
            name = "A",
            pinYin = "",
            id = "a",
            jys = "",
            classify = "",
            marketType = "",
            typeName = "",
            securityType = "",
            market = 1,
            typeUS = "",
            quoteId = "q",
            unifiedCode = "a",
        )

    private fun stockQuote(currentPrice: Double) =
        StockQuote(
            code = "a",
            market = 1,
            name = "A",
            latestPrice = currentPrice,
            changePercent = 5.88,
            changeAmount = 1.0,
            volume = 0,
            turnover = 0.0,
            amplitude = 0.0,
            turnoverRate = 0.0,
            peDynamic = 0.0,
            pb = 0.0,
            high = 0.0,
            low = 0.0,
            open = 0.0,
            preClose = 17.0,
            totalMarketCap = 0.0,
            circulatingMarketCap = 0.0,
            industry = "",
        )

    private class FakeTransactionRepository(
        private val transactions: List<Transaction>,
    ) : TransactionRepository {
        override fun getTransactions(): Flow<List<Transaction>> = flowOf(transactions)

        override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> =
            flowOf(transactions.filter { it.assetId == assetId })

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

    private class FakeAssetRepository(
        private val assets: List<Asset>,
    ) : AssetRepository {
        override fun getAssets(): Flow<List<Asset>> = flowOf(assets)

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? = error("unused")

        override suspend fun searchAssets(keyword: String): List<Asset> = error("unused")

        override suspend fun insertAssets(assets: List<Asset>) = error("unused")

        override suspend fun insertAsset(asset: Asset) = error("unused")
    }

    private class FakeQuoteCacheRepository(
        private val cached: List<QuoteSnapshot>,
    ) : QuoteCacheRepository {
        override suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshot> =
            cached.filter { it.quoteId in quoteIds }

        override fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshot>> =
            flowOf(cached.filter { it.quoteId in quoteIds })

        override suspend fun upsert(snapshot: QuoteSnapshot) = Unit

        override suspend fun upsertAll(snapshots: List<QuoteSnapshot>) = Unit
    }

    private class FakeMarketRepository(
        private val quote: suspend () -> StockQuote? = { null },
    ) : MarketRepository {
        override suspend fun getQuote(secId: String): StockQuote? = quote()

        override suspend fun search(query: String, count: Int): List<Asset> = error("unused")

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> =
            secIds.mapNotNull { quote() }

        override suspend fun getTrends(secId: String): List<StockTrend> = error("unused")

        override suspend fun getKLines(
            secId: String,
            period: KLinePeriod,
            fqType: FqType,
            startDate: String,
            endDate: String,
        ): List<KLine> = error("unused")
    }
}
