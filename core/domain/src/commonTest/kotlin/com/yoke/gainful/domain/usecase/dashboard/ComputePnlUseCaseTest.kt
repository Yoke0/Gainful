package com.yoke.gainful.domain.usecase.dashboard

import com.yoke.gainful.data.repository.KLineCacheRepository
import com.yoke.gainful.data.repository.PnlCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComputePnlUseCaseTest {
    @Test
    fun mixedTradesAndDividendsCacheOnlyMarketAndTradePnlAfterFees() =
        runTest {
            val cache = FakePnlCacheRepository()
            val transactions =
                listOf(
                    transaction("2026-11-02", TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0),
                    transaction("2026-11-03", TransactionType.DIVIDEND, amount = 50.0),
                    transaction("2026-11-03", TransactionType.BUY, quantity = 20.0, price = 11.0, amount = 223.0),
                    transaction("2026-11-03", TransactionType.SELL, quantity = 50.0, price = 13.0, amount = 647.0),
                    transaction("2026-11-03", TransactionType.DIVIDEND, assetId = "B", amount = 30.0),
                )
            val useCase =
                useCase(
                    transactions,
                    cache,
                    listOf(
                        kline("2026-11-02", close = 10.0, change = 0.0),
                        kline("2026-11-03", close = 12.0, change = 2.0),
                    ),
                )

            assertTrue(useCase())
            // 50 held shares * 2 + BUY (12 - 11) * 20 - 3 + SELL (13 - 10) * 50 - 3.
            assertEquals(264.0, cache.values["2026-11-03"])
        }

    @Test
    fun recomputeOverwritesLegacyDividendOnlyCacheWithZero() =
        runTest {
            val cache = FakePnlCacheRepository(mapOf("2026-11-03" to 50.0))
            val useCase =
                useCase(
                    listOf(transaction("2026-11-03", TransactionType.DIVIDEND, amount = 50.0)),
                    cache,
                )

            assertTrue(useCase())
            assertEquals(mapOf("2026-11-03" to 0.0), cache.values)
            assertTrue(useCase())
            assertEquals(mapOf("2026-11-03" to 0.0), cache.values)
        }

    @Test
    fun heldStockDividendDoesNotIncreaseMarketMovementPnl() =
        runTest {
            val cache = FakePnlCacheRepository(mapOf("2026-11-03" to 250.0))
            val useCase =
                useCase(
                    listOf(
                        transaction("2026-11-02", TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0),
                        transaction("2026-11-03", TransactionType.DIVIDEND, amount = 50.0),
                    ),
                    cache,
                    listOf(
                        kline("2026-11-02", close = 10.0, change = 0.0),
                        kline("2026-11-03", close = 12.0, change = 2.0),
                    ),
                )

            assertTrue(useCase())
            assertEquals(200.0, cache.values["2026-11-03"])
        }

    @Test
    fun unchangedPriceAndDividendReplaceLegacyNonzeroHeldStockCache() =
        runTest {
            val cache = FakePnlCacheRepository(mapOf("2026-11-03" to 50.0))
            val useCase =
                useCase(
                    listOf(
                        transaction("2026-11-02", TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1000.0),
                        transaction("2026-11-03", TransactionType.DIVIDEND, amount = 50.0),
                    ),
                    cache,
                    listOf(
                        kline("2026-11-02", close = 10.0, change = 0.0),
                        kline("2026-11-03", close = 10.0, change = 0.0),
                    ),
                )

            assertTrue(useCase())
            assertEquals(0.0, cache.values["2026-11-03"])
        }

    @Test
    fun emptyTransactionsClearStaleCache() =
        runTest {
            val cache = FakePnlCacheRepository(mapOf("2026-11-03" to 50.0))
            val useCase = useCase(emptyList(), cache)

            assertTrue(useCase())
            assertTrue(cache.values.isEmpty())
        }

    @Test
    fun recomputeRemovesStaleDatesOutsideTransactionRange() =
        runTest {
            val cache = FakePnlCacheRepository(mapOf("2026-10-01" to 50.0, "2026-11-03" to 50.0))
            val useCase =
                useCase(
                    listOf(transaction("2026-11-03", TransactionType.DIVIDEND, amount = 50.0)),
                    cache,
                )

            assertTrue(useCase())
            assertTrue("2026-10-01" !in cache.values)
            assertEquals(0.0, cache.values["2026-11-03"])
        }

    @Test
    fun accountDataClearDuringComputeDoesNotPersistPnlCache() =
        runTest {
            var generation = 0L
            val cache = FakePnlCacheRepository(mapOf("2026-11-03" to 50.0))
            val useCase =
                useCase(
                    listOf(transaction("2026-11-03", TransactionType.DIVIDEND, amount = 50.0)),
                    cache,
                    onKlineRead = { generation = 1L },
                    accountDataGeneration = { generation },
                )

            assertFalse(useCase())
            assertEquals(mapOf("2026-11-03" to 50.0), cache.values)
        }

    private fun useCase(
        transactions: List<Transaction>,
        cache: PnlCacheRepository,
        klines: List<KLine> = emptyList(),
        onKlineRead: (suspend () -> Unit)? = null,
        accountDataGeneration: () -> Long = { 0L },
    ) = ComputePnlUseCase(
        transactionRepository = FakeTransactionRepository(transactions),
        kLineCacheRepository = FakeKLineCacheRepository(mapOf("A" to klines), onKlineRead),
        pnlCacheRepository = cache,
        accountDataGeneration = accountDataGeneration,
    )

    private fun transaction(
        date: String,
        type: TransactionType,
        assetId: String = "A",
        quantity: Double = 0.0,
        price: Double = 0.0,
        amount: Double = 0.0,
    ): Transaction {
        val localDate = LocalDate.parse(date)
        val millis =
            LocalDateTime(localDate.year, localDate.month.ordinal + 1, localDate.day, 12, 0)
                .toInstant(TimeZoneContext.System.currentTimeZone(), TransitionHandler.USE_OFFSET_BEFORE)
                .toEpochMilliseconds()
        return Transaction(
            id = "$assetId-$type-$millis",
            assetId = assetId,
            type = type,
            quantity = quantity,
            price = price,
            amount = amount,
            tradeDate = millis,
            timestamp = millis,
        )
    }

    private fun kline(date: String, close: Double, change: Double) =
        KLine(
            date = date,
            open = close - change,
            close = close,
            high = close,
            low = close - change,
            volume = 0,
            turnover = 0.0,
            amplitude = 0.0,
            changePercent = 0.0,
            changeAmount = change,
            turnoverRate = 0.0,
        )

    private class FakePnlCacheRepository(initialValues: Map<String, Double> = emptyMap()) : PnlCacheRepository {
        val values = initialValues.toMutableMap()

        override suspend fun getDailyPnl(startDate: String, endDate: String): Map<String, Double> =
            values.filterKeys { it in startDate..endDate }

        override suspend fun saveDailyPnl(dailyPnl: Map<String, Double>) {
            // Mirror the production repository's replace semantics instead of upserting.
            values.clear()
            values.putAll(dailyPnl)
        }

        override suspend fun clear() {
            values.clear()
        }
    }

    private class FakeKLineCacheRepository(
        private val values: Map<String, List<KLine>>,
        private val onKlineRead: (suspend () -> Unit)? = null,
    ) : KLineCacheRepository {
        override suspend fun getByAssetId(
            assetId: String,
            period: KLinePeriod,
            fqType: FqType,
        ): List<KLine> {
            onKlineRead?.invoke()
            return values[assetId].orEmpty()
        }

        override suspend fun getByAssetIdAndDate(
            assetId: String,
            date: String,
            period: KLinePeriod,
            fqType: FqType,
        ): KLine? = values[assetId]?.firstOrNull { it.date == date }

        override suspend fun insertAll(
            assetId: String,
            klines: List<KLine>,
            period: KLinePeriod,
            fqType: FqType,
        ) = Unit

        override suspend fun deleteByAssetId(assetId: String) = Unit
    }

    private class FakeTransactionRepository(private val values: List<Transaction>) : TransactionRepository {
        override fun getTransactions(): Flow<List<Transaction>> = flowOf(values)

        override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> =
            flowOf(values.filter { it.assetId == assetId })

        override suspend fun getAllTransactions(): List<Transaction> = values

        override suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long): List<Transaction> =
            values.filter { it.tradeDate in startDate..endDate }

        override suspend fun getTransactionById(id: String): Transaction? = values.firstOrNull { it.id == id }

        override suspend fun insertTransaction(transaction: Transaction) = Unit

        override suspend fun insertTransactions(transactions: List<Transaction>) = Unit

        override suspend fun deleteTransaction(id: String) = Unit

        override suspend fun deleteByIds(ids: List<String>) = Unit

        override suspend fun mergeServerTransactions(transactions: List<Transaction>) = Unit

        override suspend fun updateServerUpdatedAt(id: String, updatedAt: Long) = Unit
    }
}
