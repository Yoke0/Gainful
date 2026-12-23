package com.yoke.gainful.sync

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import com.yoke.gainful.model.Transaction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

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
            assertEquals(1, market.quoteCalls)

            val second = launch { service.fetchAllHoldings() }
            runCurrent()
            assertEquals(1, market.quoteCalls)

            gate.complete(Unit)
            runCurrent()
            first.join()
            second.join()

            assertEquals(1, market.quoteCalls)
            assertEquals(1, cache.snapshots.size)
        }

    @Test
    fun refreshAfterCompletionStartsNewBatch() =
        runTest {
            val market = FakeMarketRepository()
            val service = service(market = market)

            service.fetchAllHoldings()
            service.fetchAllHoldings()

            assertEquals(2, market.quoteCalls)
        }

    private fun service(
        market: FakeMarketRepository,
        cache: FakeQuoteCacheRepository = FakeQuoteCacheRepository(),
    ) = StockPriceFetchService(
        assetRepository = FakeAssetRepository(),
        marketRepository = market,
        quoteCacheRepository = cache,
        transactionRepository = FakeTransactionRepository(),
    )

    private class FakeMarketRepository(
        private val gate: CompletableDeferred<Unit>? = null,
    ) : MarketRepository {
        var quoteCalls = 0

        override suspend fun search(
            query: String,
            count: Int,
        ): List<Asset> = emptyList()

        override suspend fun getQuote(secId: String): StockQuote {
            quoteCalls++
            gate?.await()
            return quote(secId)
        }

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> = emptyList()

        override suspend fun getTrends(secId: String): List<StockTrend> = emptyList()

        override suspend fun getKLines(
            secId: String,
            period: KLinePeriod,
            fqType: FqType,
            startDate: String,
            endDate: String,
        ): List<KLine> = emptyList()
    }

    private class FakeQuoteCacheRepository : QuoteCacheRepository {
        val snapshots = mutableListOf<QuoteSnapshot>()

        override suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshot> =
            snapshots.filter { it.quoteId in quoteIds }

        override fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshot>> =
            flowOf(snapshots.filter { it.quoteId in quoteIds })

        override suspend fun upsert(snapshot: QuoteSnapshot) {
            snapshots += snapshot
        }

        override suspend fun upsertAll(snapshots: List<QuoteSnapshot>) {
            this.snapshots += snapshots
        }
    }

    private class FakeAssetRepository : AssetRepository {
        override fun getAssets(): Flow<List<Asset>> = flowOf(listOf(asset("A")))

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? = null

        override suspend fun searchAssets(keyword: String): List<Asset> = emptyList()

        override suspend fun insertAssets(assets: List<Asset>) = Unit

        override suspend fun insertAsset(asset: Asset) = Unit
    }

    private class FakeTransactionRepository : TransactionRepository {
        override fun getTransactions(): Flow<List<Transaction>> = flowOf(emptyList())

        override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> = flowOf(emptyList())

        override suspend fun getAllTransactions(): List<Transaction> = emptyList()

        override suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long): List<Transaction> = emptyList()

        override suspend fun getTransactionById(id: String): Transaction? = null

        override suspend fun insertTransaction(transaction: Transaction) = Unit

        override suspend fun insertTransactions(transactions: List<Transaction>) = Unit

        override suspend fun deleteTransaction(id: String) = Unit

        override suspend fun deleteByIds(ids: List<String>) = Unit

        override suspend fun mergeServerTransactions(transactions: List<Transaction>) = Unit

        override suspend fun updateServerUpdatedAt(id: String, updatedAt: Long) = Unit
    }

    private companion object {
        fun asset(quoteId: String) =
            Asset(
                innerCode = quoteId,
                code = quoteId,
                name = "Stock $quoteId",
                pinYin = "",
                id = quoteId,
                jys = "",
                classify = "",
                marketType = "",
                typeName = "",
                securityType = "",
                market = 1,
                typeUS = "",
                quoteId = quoteId,
                unifiedCode = quoteId,
            )

        fun quote(secId: String) =
            StockQuote(
                code = secId,
                market = 1,
                name = "Stock $secId",
                latestPrice = 10.0,
                changePercent = 0.0,
                changeAmount = 0.0,
                volume = 0,
                turnover = 0.0,
                amplitude = 0.0,
                turnoverRate = 0.0,
                peDynamic = 0.0,
                pb = 0.0,
                high = 10.0,
                low = 10.0,
                open = 10.0,
                preClose = 10.0,
                totalMarketCap = 0.0,
                circulatingMarketCap = 0.0,
                industry = "",
            )
    }
}
