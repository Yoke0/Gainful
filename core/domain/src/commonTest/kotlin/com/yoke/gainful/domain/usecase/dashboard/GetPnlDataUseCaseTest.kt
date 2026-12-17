package com.yoke.gainful.domain.usecase.dashboard

import com.yoke.gainful.common.time.TimeProvider
import com.yoke.gainful.data.repository.KLineCacheRepository
import com.yoke.gainful.data.repository.PnlCacheRepository
import com.yoke.gainful.domain.FixedTimeProvider
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class GetPnlDataUseCaseTest {
    private val timeZone = TimeZone.of("Asia/Shanghai")
    private val timeProvider = FixedTimeProvider(Instant.parse("2026-12-10T04:00:00Z"), timeZone)

    @Test
    fun weekendCellsAreEmptyAndExcludedFromEveryPeriod() =
        runTest {
            val values = (1..30).associate { day -> "2026-11-${day.toString().padStart(2, '0')}" to 10.0 }
            val useCase =
                GetPnlDataUseCase(
                    timeProvider = timeProvider,
                    pnlCacheRepository = FakePnlCacheRepository(values),
                    kLineCacheRepository = FakeKLineCacheRepository(emptyMap()),
                )
            val transactions = listOf(transaction(LocalDate(2026, 11, 1), TransactionType.BUY, quantity = 1.0, price = 10.0, amount = 10.0))

            val day = useCase(transactions, PnlPeriodType.DAY, 2026, 11)
            assertEquals(210.0, day.totalPnl)
            assertNull(day.cells.first { it.day == 7 }.value)
            assertNull(day.cells.first { it.day == 8 }.value)
            assertNull(day.cells.first { it.day == 14 }.value)

            assertEquals(210.0, useCase(transactions, PnlPeriodType.WEEK, 2026, 11).totalPnl)
            assertEquals(210.0, useCase(transactions, PnlPeriodType.MONTH, 2026, 11).totalPnl)
            assertEquals(210.0, useCase(transactions, PnlPeriodType.YEAR, 2026, 11).totalPnl)
        }

    @Test
    fun holdingDailyPnlCapturesTimeOnce() =
        runTest {
            val provider =
                CountingTimeProvider(
                    instant = Instant.parse("2026-12-10T04:00:00Z"),
                    zone = timeZone,
                )
            val useCase =
                GetPnlDataUseCase(
                    pnlCacheRepository = FakePnlCacheRepository(emptyMap()),
                    kLineCacheRepository = FakeKLineCacheRepository(emptyMap()),
                    timeProvider = provider,
                )
            val transactions =
                listOf(
                    transaction(LocalDate(2026, 12, 1), TransactionType.BUY, quantity = 1.0, price = 10.0, amount = 10.0),
                )

            useCase.getHoldingDailyPnl(transactions, listOf("A"), LocalDate(2026, 12, 1))

            assertEquals(1, provider.nowCalls)
        }

    @Test
    fun holdingDailyPnlUsesTradingDaysAndExcludesDividends() =
        runTest {
            val useCase =
                GetPnlDataUseCase(
                    timeProvider = timeProvider,
                    pnlCacheRepository = FakePnlCacheRepository(emptyMap()),
                    kLineCacheRepository =
                        FakeKLineCacheRepository(
                            mapOf(
                                "A" to
                                    listOf(
                                        kline("2026-11-02", close = 10.0, change = 0.0),
                                        kline("2026-11-03", close = 10.2, change = 0.2),
                                        kline("2026-11-04", close = 10.5, change = 0.3),
                                    ),
                            ),
                        ),
                )
            val transactions =
                listOf(
                    transaction(LocalDate(2026, 11, 2), TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1_000.0),
                    transaction(LocalDate(2026, 11, 4), TransactionType.DIVIDEND, amount = 50.0),
                )

            val result = useCase.getHoldingDailyPnl(transactions, listOf("A"), startDate = LocalDate(2026, 11, 3))

            assertEquals(listOf(20.0, 30.0), result["A"])
            assertEquals(
                listOf(30.0),
                useCase.getHoldingDailyPnl(transactions, listOf("A"), startDate = LocalDate(2026, 11, 4))["A"],
            )
        }

    @Test
    fun heldStockDividendIsDisplayedButNotIncludedInPnl() =
        runTest {
            val useCase =
                GetPnlDataUseCase(
                    timeProvider = timeProvider,
                    pnlCacheRepository = FakePnlCacheRepository(emptyMap()),
                    kLineCacheRepository =
                        FakeKLineCacheRepository(
                            mapOf(
                                "A" to
                                    listOf(
                                        kline("2026-11-02", close = 10.0, change = 0.0),
                                        kline("2026-11-03", close = 10.5, change = 0.5),
                                    ),
                            ),
                        ),
                )
            val transactions =
                listOf(
                    transaction(LocalDate(2026, 11, 2), TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1_000.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.DIVIDEND, amount = 50.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.DIVIDEND, assetId = "B", amount = 30.0),
                )

            val details =
                useCase.getStockPnlDetails(
                    transactions = transactions,
                    date = LocalDate(2026, 11, 3),
                    stockNames = mapOf("A" to "Stock A", "B" to "Stock B"),
                )

            val held = details.first { it.assetId == "A" }
            assertEquals(50.0, held.dividend)
            assertEquals(50.0, held.pnl)

            val dividendOnly = details.first { it.assetId == "B" }
            assertEquals(30.0, dividendOnly.dividend)
            assertEquals(0.0, dividendOnly.pnl)
        }

    @Test
    fun heldStockIncludesEveryBuySellAndFee() =
        runTest {
            val useCase = useCase(listOf(kline("2026-11-02", 10.0, 0.0), kline("2026-11-03", 11.0, 1.0)))
            val transactions =
                listOf(
                    transaction(LocalDate(2026, 11, 2), TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1_000.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.BUY, quantity = 20.0, price = 10.5, amount = 211.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.SELL, quantity = 30.0, price = 10.8, amount = 322.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.SELL, quantity = 10.0, price = 10.7, amount = 106.0),
                )

            val detail = useCase.getStockPnlDetails(transactions, LocalDate(2026, 11, 3)).single()

            assertEquals(60.0, detail.positionQuantity)
            assertEquals(60.0, detail.positionPnl)
            assertEquals(41.0, detail.tradePnl, 0.0001)
            assertEquals(1.0, detail.buyFee)
            assertEquals(3.0, detail.sellFee)
            assertEquals(97.0, detail.pnl, 0.0001)
            assertEquals(
                detail.pnl,
                useCase.getHoldingDailyPnl(transactions, listOf("A"), startDate = LocalDate(2026, 11, 3)).getValue("A").single(),
                0.0001,
            )
        }

    @Test
    fun dividendDoesNotSuppressSameDayFirstBuy() =
        runTest {
            val useCase = useCase(listOf(kline("2026-11-02", 11.0, 1.0)))
            val transactions =
                listOf(
                    transaction(LocalDate(2026, 11, 2), TransactionType.DIVIDEND, amount = 50.0),
                    transaction(LocalDate(2026, 11, 2), TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1_002.0),
                )

            val detail = useCase.getStockPnlDetails(transactions, LocalDate(2026, 11, 2)).single()

            assertEquals(50.0, detail.dividend)
            assertEquals(100.0, detail.tradePnl)
            assertEquals(2.0, detail.buyFee)
            assertEquals(98.0, detail.pnl)
            assertEquals(detail, useCase.getStockPnlDetails(transactions.reversed(), LocalDate(2026, 11, 2)).single())
        }

    @Test
    fun dateRangeIncludesRepeatedTradeOnlyDays() =
        runTest {
            val useCase =
                useCase(
                    listOf(
                        kline("2026-11-01", 9.0, 0.0),
                        kline("2026-11-02", 11.0, 2.0),
                        kline("2026-11-03", 12.0, 1.0),
                    ),
                )
            val transactions =
                listOf(
                    transaction(LocalDate(2026, 11, 2), TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1_001.0),
                    transaction(LocalDate(2026, 11, 2), TransactionType.SELL, quantity = 100.0, price = 10.5, amount = 1_048.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.BUY, quantity = 100.0, price = 11.0, amount = 1_101.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.SELL, quantity = 100.0, price = 11.5, amount = 1_148.0),
                )

            val detail = useCase.getStockPnlDetails(transactions, LocalDate(2026, 11, 2), LocalDate(2026, 11, 3)).single()
            val dailyDetails = (2..3).map { day -> useCase.getStockPnlDetails(transactions, LocalDate(2026, 11, day)).single() }

            assertEquals(394.0, detail.pnl)
            assertEquals(dailyDetails.sumOf { it.pnl }, detail.pnl)
            assertEquals(2.0, detail.buyFee)
            assertEquals(4.0, detail.sellFee)
            assertEquals(400.0, detail.tradeQuantity)
        }

    @Test
    fun missingKlinesStillIncludeAllFeesAndDisplayDividends() =
        runTest {
            val useCase = useCase(emptyList())
            val transactions =
                listOf(
                    transaction(LocalDate(2026, 11, 2), TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1_000.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.BUY, quantity = 10.0, price = 10.0, amount = 102.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.SELL, quantity = 20.0, price = 10.0, amount = 197.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.DIVIDEND, amount = 50.0),
                )

            val detail = useCase.getStockPnlDetails(transactions, LocalDate(2026, 11, 3)).single()

            assertEquals(0.0, detail.positionPnl)
            assertEquals(0.0, detail.tradePnl)
            assertEquals(5.0, detail.fee)
            assertEquals(-5.0, detail.pnl)
            assertEquals(50.0, detail.dividend)
        }

    @Test
    fun dividendDatesNormalizeBothLegacyAndUpdatedCacheValues() =
        runTest {
            val transactions =
                listOf(
                    transaction(LocalDate(2026, 11, 2), TransactionType.BUY, quantity = 100.0, price = 10.0, amount = 1_000.0),
                    transaction(LocalDate(2026, 11, 3), TransactionType.DIVIDEND, amount = 50.0),
                )
            val klines = listOf(kline("2026-11-02", 10.0, 0.0), kline("2026-11-03", 10.5, 0.5))
            for (cachedDividendDay in listOf(100.0, 50.0)) {
                val useCase =
                    GetPnlDataUseCase(
                        pnlCacheRepository = FakePnlCacheRepository(mapOf("2026-11-03" to cachedDividendDay, "2026-11-04" to 20.0)),
                        kLineCacheRepository = FakeKLineCacheRepository(mapOf("A" to klines)),
                        timeProvider = timeProvider,
                    )

                val result = useCase(transactions, PnlPeriodType.DAY, 2026, 11)

                assertEquals(50.0, result.cells.first { it.day == 3 }.value)
                assertEquals(20.0, result.cells.first { it.day == 4 }.value)
                assertEquals(70.0, result.totalPnl)
            }
        }

    @Test
    fun legacyDividendOnlyCacheDoesNotContributeToAnyPeriod() =
        runTest {
            val useCase =
                GetPnlDataUseCase(
                    pnlCacheRepository = FakePnlCacheRepository(mapOf("2026-11-03" to 50.0)),
                    kLineCacheRepository = FakeKLineCacheRepository(emptyMap()),
                    timeProvider = timeProvider,
                )
            val transactions = listOf(transaction(LocalDate(2026, 11, 3), TransactionType.DIVIDEND, amount = 50.0))

            for (period in PnlPeriodType.entries) {
                assertEquals(0.0, useCase(transactions, period, 2026, 11).totalPnl)
            }
        }

    private fun useCase(klines: List<KLine>): GetPnlDataUseCase =
        GetPnlDataUseCase(
            pnlCacheRepository = FakePnlCacheRepository(emptyMap()),
            kLineCacheRepository = FakeKLineCacheRepository(mapOf("A" to klines)),
            timeProvider = timeProvider,
        )

    private fun transaction(
        date: LocalDate,
        type: TransactionType,
        assetId: String = "A",
        quantity: Double = 0.0,
        price: Double = 0.0,
        amount: Double = 0.0,
    ): Transaction {
        val millis =
            LocalDateTime(
                date.year,
                date.month.ordinal + 1,
                date.day,
                12,
                0,
            ).toInstant(timeZone).toEpochMilliseconds()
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

    private class CountingTimeProvider(
        private val instant: Instant,
        private val zone: TimeZone,
    ) : TimeProvider {
        var nowCalls = 0

        override fun now(): Instant {
            nowCalls++
            return instant
        }

        override fun timeZone(): TimeZone = zone
    }

    private fun kline(date: String, close: Double, change: Double): KLine =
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

    private class FakePnlCacheRepository(
        private val values: Map<String, Double>,
    ) : PnlCacheRepository {
        override suspend fun getDailyPnl(startDate: String, endDate: String): Map<String, Double> = values

        override suspend fun saveDailyPnl(dailyPnl: Map<String, Double>) = Unit

        override suspend fun clear() = Unit
    }

    private class FakeKLineCacheRepository(
        private val values: Map<String, List<KLine>>,
    ) : KLineCacheRepository {
        override suspend fun getByAssetId(
            assetId: String,
            period: KLinePeriod,
            fqType: FqType,
        ): List<KLine> = values[assetId].orEmpty()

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
}
