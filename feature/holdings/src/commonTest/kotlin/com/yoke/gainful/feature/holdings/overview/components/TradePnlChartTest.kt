package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.ui.unit.dp
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

class TradePnlChartTest {
    private val timeZone = TimeZoneContext.System.get("Asia/Shanghai")

    @Test
    fun barsAreSortedNewestFirstAndUseCurrentPricePnl() {
        val trades =
            listOf(
                transaction(id = "new", type = TransactionType.BUY, quantity = 10.0, price = 10.0, amount = 100.0, date = 3),
                transaction(id = "old", type = TransactionType.SELL, quantity = 10.0, price = 20.0, amount = 200.0, date = 1),
            )

        val bars = buildTradePnlBars(trades, currentPrice = 15.0, timeZone = timeZone)

        assertEquals(listOf("new", "old"), bars.map { it.id })
        assertEquals(50.0, bars[0].pnl, 1e-9)
        assertEquals(50.0, bars[1].pnl, 1e-9)
    }

    @Test
    fun barsMarkYearStartWhenYearChanges() {
        val trades =
            listOf(
                transaction(id = "2026-late", type = TransactionType.BUY, date = epoch(2026, 5, 10)),
                transaction(id = "2026-early", type = TransactionType.BUY, date = epoch(2026, 1, 5)),
                transaction(id = "2025-late", type = TransactionType.BUY, date = epoch(2025, 12, 18)),
                transaction(id = "2025-early", type = TransactionType.BUY, date = epoch(2025, 6, 30)),
            )

        val bars = buildTradePnlBars(trades, currentPrice = 10.0, timeZone = timeZone)

        assertEquals(
            listOf("2026-late", "2026-early", "2025-late", "2025-early"),
            bars.map { it.id },
        )
        assertEquals(listOf(2026, 2026, 2025, 2025), bars.map { it.year })
        assertEquals(listOf(true, false, true, false), bars.map { it.isYearStart })
    }

    @Test
    fun sameDayTradesAreSortedByTimestampNewestFirst() {
        val trades =
            listOf(
                transaction(id = "morning", type = TransactionType.BUY, date = 1, timestamp = 1),
                transaction(id = "afternoon", type = TransactionType.BUY, date = 1, timestamp = 2),
            )

        val bars = buildTradePnlBars(trades, currentPrice = 15.0, timeZone = timeZone)

        assertEquals(listOf("afternoon", "morning"), bars.map { it.id })
    }

    @Test
    fun geometryUsesCombinedRangeForZeroLine() {
        val geometry = computeTradeChartGeometry(listOf(100.0, -50.0))

        assertEquals(70.dp, geometry.zeroY)
        assertEquals(14.dp, geometry.bars[0].top)
        assertEquals(56.dp, geometry.bars[0].height)
        assertEquals(2.dp, geometry.bars[0].labelTop)
        assertEquals(70.dp, geometry.bars[1].top)
        assertEquals(28.dp, geometry.bars[1].height)
        assertEquals(100.dp, geometry.bars[1].labelTop)
    }

    @Test
    fun allPositivePutsZeroLineAtBottom() {
        val geometry = computeTradeChartGeometry(listOf(10.0, 20.0))

        assertEquals(98.dp, geometry.zeroY)
        assertEquals(56.dp, geometry.bars[0].top)
        assertEquals(42.dp, geometry.bars[0].height)
        assertEquals(14.dp, geometry.bars[1].top)
        assertEquals(84.dp, geometry.bars[1].height)
    }

    @Test
    fun allNegativePutsZeroLineAtTop() {
        val geometry = computeTradeChartGeometry(listOf(-10.0, -20.0))

        assertEquals(14.dp, geometry.zeroY)
        assertEquals(14.dp, geometry.bars[0].top)
        assertEquals(42.dp, geometry.bars[0].height)
        assertEquals(58.dp, geometry.bars[0].labelTop)
        assertEquals(14.dp, geometry.bars[1].top)
        assertEquals(84.dp, geometry.bars[1].height)
        assertEquals(100.dp, geometry.bars[1].labelTop)
    }

    @Test
    fun zeroRangeKeepsMinimumBars() {
        val geometry = computeTradeChartGeometry(listOf(0.0, 0.0))

        assertEquals(56.dp, geometry.zeroY)
        assertEquals(2.dp, geometry.bars[0].height)
        assertEquals(2.dp, geometry.bars[1].height)
    }

    @Test
    fun compactValueFormatting() {
        assertEquals("0", formatChartPnl(0.0))
        assertEquals("+1,049", formatChartPnl(1049.0))
        assertEquals("-1,089", formatChartPnl(-1089.0))
        assertEquals("+1.05", formatChartPnl(10_500.0))
        assertEquals("-1.49", formatChartPnl(-14_900.0))
    }

    private fun epoch(year: Int, month: Int, day: Int): Long {
        return LocalDateTime(year, month, day, 12, 0).toInstant(timeZone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
    }

    private fun transaction(
        id: String,
        type: TransactionType,
        quantity: Double = 0.0,
        price: Double = 0.0,
        amount: Double = 0.0,
        date: Long,
        timestamp: Long = date,
    ) = Transaction(
        id = id,
        assetId = "a",
        type = type,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = date,
        timestamp = timestamp,
    )
}
