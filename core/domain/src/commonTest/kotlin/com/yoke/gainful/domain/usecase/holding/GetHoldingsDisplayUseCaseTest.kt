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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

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

    private class Assets(private val assets: List<Asset>) : AssetRepository {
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

    private class EmptyMarketRepository : MarketRepository {
        override suspend fun getQuote(secId: String): StockQuote? = null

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

    private class Transactions : TransactionRepository {
        override fun getTransactions(): Flow<List<Transaction>> =
            flowOf(
                listOf(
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

        override suspend fun updateId(oldId: String, newId: String) = error("unused")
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
