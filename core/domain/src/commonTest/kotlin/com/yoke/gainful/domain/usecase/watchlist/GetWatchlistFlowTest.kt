package com.yoke.gainful.domain.usecase.watchlist

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.WatchlistRepository
import com.yoke.gainful.domain.usecase.holding.GetHoldingsUseCase
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.WatchlistAddResult
import com.yoke.gainful.model.WatchlistEntry
import com.yoke.gainful.model.WatchlistItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GetWatchlistFlowTest {
    @Test
    fun invoke_emitsLocalMembershipAndReorderedItemsWhileQuotesAreSuspended() =
        runTest {
            val watchlist = FakeWatchlistRepository(listOf("a", "b"))
            val market = SuspendedMarketRepository()
            val cache = EmptyQuoteCacheRepository()
            val useCase =
                GetWatchlistUseCase(
                    watchlistRepository = watchlist,
                    assetRepository = FakeAssetRepository(listOf(asset("a"), asset("b"))),
                    quoteCacheRepository = cache,
                    getHoldingsUseCase = GetHoldingsUseCase(EmptyTransactionRepository()),
                    ensureQuotes = EnsureQuotesUseCase(market, cache),
                )
            val emissions = mutableListOf<List<WatchlistItem>>()
            val collection = backgroundScope.launch { useCase().collect { emissions += it } }

            runCurrent()

            assertEquals(listOf("a", "b"), emissions.last().map { it.quoteId })
            assertTrue(emissions.last().all { !it.hasQuote })
            assertEquals(2, market.activeRequests)

            watchlist.ids.value = listOf("b", "a")
            runCurrent()

            assertEquals(listOf("b", "a"), emissions.last().map { it.quoteId })
            assertEquals(2, market.cancelledRequests)
            assertEquals(2, market.activeRequests)

            watchlist.ids.value = emptyList()
            runCurrent()

            assertTrue(emissions.last().isEmpty())
            assertEquals(0, market.activeRequests)
            assertEquals(4, market.cancelledRequests)
            collection.cancel()
            runCurrent()
            assertFalse(collection.isActive)
        }

    private class FakeWatchlistRepository(initial: List<String>) : WatchlistRepository {
        val ids = MutableStateFlow(initial)
        override val entries: Flow<List<WatchlistEntry>> =
            ids.map { ids -> ids.map { WatchlistEntry(it) } }

        override suspend fun add(quoteId: String): WatchlistAddResult = error("unused")

        override suspend fun remove(quoteId: String) = error("unused")

        override suspend fun setOrder(quoteIds: List<String>) = error("unused")
    }

    private class FakeAssetRepository(private val assets: List<Asset>) : AssetRepository {
        override fun getAssets(): Flow<List<Asset>> = flowOf(assets)

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? = error("unused")

        override suspend fun searchAssets(keyword: String): List<Asset> = error("unused")

        override suspend fun insertAssets(assets: List<Asset>) = error("unused")

        override suspend fun insertAsset(asset: Asset) = error("unused")
    }

    private class EmptyQuoteCacheRepository : QuoteCacheRepository {
        override suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshot> = emptyList()

        override fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshot>> = flowOf(emptyList())

        override suspend fun upsert(snapshot: QuoteSnapshot) = error("unused")

        override suspend fun upsertAll(snapshots: List<QuoteSnapshot>) = error("unused")
    }

    private class SuspendedMarketRepository : MarketRepository {
        var activeRequests = 0
        var cancelledRequests = 0

        override suspend fun getQuote(secId: String): StockQuote? {
            activeRequests++
            try {
                awaitCancellation()
            } finally {
                activeRequests--
                cancelledRequests++
            }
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
        ): List<KLine> = error("unused")
    }

    private class EmptyTransactionRepository : TransactionRepository {
        override fun getTransactions(): Flow<List<Transaction>> = flowOf(emptyList())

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

    private fun asset(id: String) =
        Asset(
            innerCode = id,
            code = id,
            name = id,
            pinYin = "",
            id = id,
            jys = "",
            classify = "",
            marketType = "",
            typeName = "",
            securityType = "",
            market = 1,
            typeUS = "",
            quoteId = id,
            unifiedCode = id,
        )
}
