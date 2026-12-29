package com.yoke.gainful.domain.usecase.quote

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.WatchlistRepository
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.model.WatchlistAddResult
import com.yoke.gainful.model.WatchlistEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GetQuoteUniverseUseCaseTest {
    @Test
    fun unionsTradedAssetsAndWatchlistThenDeduplicates() =
        runTest {
            val assets =
                listOf(
                    asset(innerCode = "inner-a", code = "600519", unifiedCode = "A", quoteId = "1.600519"),
                    asset(innerCode = "inner-b", code = "000858", unifiedCode = "B", quoteId = "0.000858"),
                    asset(innerCode = "inner-c", code = "300750", unifiedCode = "C", quoteId = "0.300750"),
                    asset(innerCode = "stale", code = "999999", unifiedCode = "D", quoteId = "1.999999"),
                )
            val transactions =
                listOf(
                    transaction("A"),
                    transaction("000858"),
                    transaction("inner-c"),
                )
            val watchlist =
                listOf(
                    WatchlistEntry("0.000858"),
                    WatchlistEntry("1.601318"),
                    WatchlistEntry("1.600519"),
                )
            val useCase =
                GetQuoteUniverseUseCase(
                    transactionRepository = FakeTransactionRepository(transactions),
                    assetRepository = FakeAssetRepository(assets),
                    watchlistRepository = FakeWatchlistRepository(watchlist),
                )

            assertEquals(
                listOf("1.600519", "0.000858", "0.300750", "1.601318"),
                useCase(),
            )
        }

    @Test
    fun excludesCachedAssetsThatWereNeverTradedOrFollowed() =
        runTest {
            val useCase =
                GetQuoteUniverseUseCase(
                    transactionRepository = FakeTransactionRepository(emptyList()),
                    assetRepository =
                        FakeAssetRepository(
                            listOf(
                                asset(innerCode = "stale", code = "999999", unifiedCode = "STALE", quoteId = "1.999999"),
                            ),
                        ),
                    watchlistRepository = FakeWatchlistRepository(emptyList()),
                )

            assertEquals(emptyList(), useCase())
        }

    @Test
    fun ignoresBlankWatchlistIdsAndKeepsEntriesWithoutLocalAssets() =
        runTest {
            val useCase =
                GetQuoteUniverseUseCase(
                    transactionRepository = FakeTransactionRepository(emptyList()),
                    assetRepository = FakeAssetRepository(emptyList()),
                    watchlistRepository =
                        FakeWatchlistRepository(
                            listOf(
                                WatchlistEntry(" "),
                                WatchlistEntry("0.000001"),
                                WatchlistEntry("0.000001"),
                            ),
                        ),
                )

            assertEquals(listOf("0.000001"), useCase())
        }

    @Test
    fun excludesDividendOnlyAssetsFromTheQuoteUniverse() =
        runTest {
            val useCase =
                GetQuoteUniverseUseCase(
                    transactionRepository =
                        FakeTransactionRepository(
                            listOf(transaction("D", TransactionType.DIVIDEND)),
                        ),
                    assetRepository =
                        FakeAssetRepository(
                            listOf(asset("inner-d", "600036", "D", "1.600036")),
                        ),
                    watchlistRepository = FakeWatchlistRepository(emptyList()),
                )

            assertTrue(useCase().isEmpty())
        }

    private class FakeTransactionRepository(
        private val transactions: List<Transaction>,
    ) : TransactionRepository {
        override fun getTransactions(): Flow<List<Transaction>> = flowOf(transactions)

        override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> =
            flowOf(transactions.filter { it.assetId == assetId })

        override suspend fun getAllTransactions(): List<Transaction> = transactions

        override suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long): List<Transaction> = emptyList()

        override suspend fun getTransactionById(id: String): Transaction? = transactions.firstOrNull { it.id == id }

        override suspend fun insertTransaction(transaction: Transaction) = Unit

        override suspend fun insertTransactions(transactions: List<Transaction>) = Unit

        override suspend fun deleteTransaction(id: String) = Unit

        override suspend fun deleteByIds(ids: List<String>) = Unit

        override suspend fun mergeServerTransactions(transactions: List<Transaction>) = Unit

        override suspend fun updateServerUpdatedAt(id: String, updatedAt: Long) = Unit
    }

    private class FakeAssetRepository(
        private val assets: List<Asset>,
    ) : AssetRepository {
        override fun getAssets(): Flow<List<Asset>> = flowOf(assets)

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? =
            assets.firstOrNull { it.innerCode == innerCode }

        override suspend fun searchAssets(keyword: String): List<Asset> = emptyList()

        override suspend fun insertAssets(assets: List<Asset>) = Unit

        override suspend fun insertAsset(asset: Asset) = Unit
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

        fun transaction(
            assetId: String,
            type: TransactionType = TransactionType.BUY,
        ) =
            Transaction(
                id = "tx-$assetId",
                assetId = assetId,
                type = type,
                tradeDate = 1L,
                timestamp = 1L,
            )
    }
}
