package com.yoke.gainful.ui

import androidx.compose.ui.geometry.Offset
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DailyPriceChartTest {
    private val timeZone = TimeZoneContext.System.get("Asia/Shanghai")

    @Test
    fun groupsSameDayAndTypeWithWeightedPrice() {
        val kLines = listOf(kline("2024-01-02"), kline("2024-01-03"), kline("2024-01-04"))
        val transactions =
            listOf(
                tx(TransactionType.BUY, quantity = 100.0, price = 10.0, date = at(2024, 1, 3)),
                tx(TransactionType.BUY, quantity = 100.0, price = 20.0, date = at(2024, 1, 3)),
                tx(TransactionType.SELL, quantity = 50.0, price = 30.0, date = at(2024, 1, 3)),
            )

        val markers = buildTradeMarkers(kLines, transactions, timeZone)

        assertEquals(2, markers.size)
        val buy = markers.first { it.type == TransactionType.BUY }
        assertEquals(1, buy.index)
        assertEquals(15.0, buy.price)
        assertEquals(2, buy.transactions.size)
        val sell = markers.first { it.type == TransactionType.SELL }
        assertEquals(1, sell.index)
        assertEquals(30.0, sell.price)
    }

    @Test
    fun snapsWeekendTradeToPreviousTradingDay() {
        val kLines = listOf(kline("2024-01-04"), kline("2024-01-05"))
        val transactions = listOf(tx(TransactionType.BUY, quantity = 100.0, price = 10.0, date = at(2024, 1, 6)))

        val marker = buildTradeMarkers(kLines, transactions, timeZone).single()

        assertEquals(1, marker.index)
        assertEquals("2024-01-06", marker.date)
    }

    @Test
    fun skipsTradesBeforeFirstCandle() {
        val kLines = listOf(kline("2024-01-04"), kline("2024-01-05"))
        val transactions = listOf(tx(TransactionType.BUY, quantity = 100.0, price = 10.0, date = at(2024, 1, 2)))

        assertTrue(buildTradeMarkers(kLines, transactions, timeZone).isEmpty())
    }

    @Test
    fun ignoresDividends() {
        val kLines = listOf(kline("2024-01-02"), kline("2024-01-03"))
        val transactions =
            listOf(
                tx(TransactionType.DIVIDEND, amount = 100.0, date = at(2024, 1, 3)),
            )

        assertTrue(buildTradeMarkers(kLines, transactions, timeZone).isEmpty())
    }

    @Test
    fun formatsAxisLabelsByVisibleSpan() {
        assertEquals("01-05", formatDayAxisLabel("2024-01-05", spanDays = 30))
        assertEquals("24/01", formatDayAxisLabel("2024-01-05", spanDays = 365))
        assertEquals("2024/01", formatDayAxisLabel("2024-01-05", spanDays = 1500))
    }

    @Test
    fun computesRangeStatsFromVisibleWindow() {
        val visible =
            listOf(
                kline("2024-01-02", close = 10.0, high = 12.0, low = 9.0),
                kline("2024-01-03", close = 12.0, high = 13.0, low = 8.0),
            )

        val stats = dailyRangeStats(visible)

        assertEquals(20.0, stats?.changePercent)
        assertEquals(13.0, stats?.high)
        assertEquals(8.0, stats?.low)
    }

    @Test
    fun accumulatesSubPointDragMovement() {
        var pan = 50f
        repeat(10) {
            pan = dailyPanPosition(pan, deltaX = 2f, pointStep = 10f, maxPan = 100)
        }
        assertEquals(48, pan.roundToInt())
    }

    @Test
    fun clampsPanAndAllowsImmediateDirectionReversal() {
        val atStart = dailyPanPosition(0.2f, deltaX = 10f, pointStep = 10f, maxPan = 100)
        assertEquals(0f, atStart)
        assertEquals(1f, dailyPanPosition(atStart, deltaX = -10f, pointStep = 10f, maxPan = 100))
        assertEquals(100f, dailyPanPosition(99.8f, deltaX = -10f, pointStep = 10f, maxPan = 100))
    }

    @Test
    fun rejectsSelectionOutsideVisibleWindowOrReplacementData() {
        assertNull(dailyVisibleIndex(5, pan = 10, visibleCount = 20))
        assertNull(dailyVisibleIndex(30, pan = 10, visibleCount = 20))
        assertNull(dailyVisibleIndex(100, pan = 0, visibleCount = 5))
        assertNull(dailyVisibleIndex(null, pan = 0, visibleCount = 5))
        assertEquals(10, dailyVisibleIndex(10, pan = 10, visibleCount = 20))
        assertEquals(29, dailyVisibleIndex(29, pan = 10, visibleCount = 20))
    }

    @Test
    fun selectsNearestMarkerWithinOverlappingHitAreas() {
        val markers =
            buildTradeMarkers(
                listOf(kline("2024-01-03")),
                listOf(
                    tx(TransactionType.BUY, quantity = 100.0, price = 10.0, date = at(2024, 1, 3)),
                    tx(TransactionType.SELL, quantity = 100.0, price = 20.0, date = at(2024, 1, 3)),
                ),
                timeZone,
            )
        val nearest = nearestTradeMarker(markers, Offset(0f, 19f), hitRadius = 18f) { Offset(0f, it.price.toFloat()) }
        assertEquals(TransactionType.SELL, nearest?.type)
        assertNull(nearestTradeMarker(markers, Offset(100f, 100f), hitRadius = 18f) { Offset(0f, it.price.toFloat()) })
    }

    @Test
    fun selectsTopmostMarkerWhenCentersCoincide() {
        val markers =
            buildTradeMarkers(
                listOf(kline("2024-01-03")),
                listOf(
                    tx(TransactionType.BUY, quantity = 100.0, price = 10.0, date = at(2024, 1, 3)),
                    tx(TransactionType.SELL, quantity = 100.0, price = 10.0, date = at(2024, 1, 3)),
                ),
                timeZone,
            )
        val nearest = nearestTradeMarker(markers, Offset.Zero, hitRadius = 18f) { Offset.Zero }
        assertEquals(markers.last(), nearest)
    }

    @Test
    fun candlestickVisibleIndicesUseTheFixedCandleSlot() {
        assertEquals(100..166, kLineVisibleIndices(600f, 400f, 6f, 200))
        assertEquals(0..66, kLineVisibleIndices(0f, 400f, 6f, 200))
        assertTrue(kLineVisibleIndices(0f, 0f, 6f, 200).isEmpty())
        assertTrue(kLineVisibleIndices(0f, 400f, 6f, 0).isEmpty())
    }

    @Test
    fun shortCandleSeriesStaysLeftAligned() {
        assertEquals(0f, kLineMaxScroll(24, 9.5f, 278f))
        assertEquals(0..23, kLineVisibleIndices(0f, 278f, 9.5f, 24))

        val maxScroll = kLineMaxScroll(54, 9.5f, 278f)
        assertEquals(235f, maxScroll, 0.01f)
        val latest = kLineVisibleIndices(maxScroll, 278f, 9.5f, 54)
        assertEquals(53, latest.last)
        assertTrue(latest.first > 0)
    }

    @Test
    fun singleCandleDateLabelStaysInsideThePlot() {
        assertEquals(6f, kLineSingleLabelLeft(center = 10.75f, labelWidth = 30f, plotLeft = 6f, plotWidth = 278f))
        assertEquals(254f, kLineSingleLabelLeft(center = 280f, labelWidth = 30f, plotLeft = 6f, plotWidth = 278f))
        assertEquals(85f, kLineSingleLabelLeft(center = 100f, labelWidth = 30f, plotLeft = 6f, plotWidth = 278f))
    }

    @Test
    fun movingAverageDrawRangeIncludesOnlyVisiblePointsAndNeighbors() {
        assertEquals(49..61, kLineMaDrawIndices(50..60, 10000))
        assertEquals(0..6, kLineMaDrawIndices(0..5, 10))
        assertEquals(4..9, kLineMaDrawIndices(5..9, 10))
        assertTrue(kLineMaDrawIndices(IntRange.EMPTY, 10).isEmpty())
        assertTrue(kLineMaDrawIndices(0..5, 0).isEmpty())
    }

    @Test
    fun kLineLegendValuesFollowTheSelectedOrLatestVisibleIndex() {
        val maData =
            listOf(
                listOf(null, 1.0),
                listOf(null, 2.0),
                listOf(null, 3.0),
            )

        assertEquals(KLineLegend(), kLineLegendAt(maData, 0))
        assertEquals(KLineLegend(ma5 = 1.0, ma10 = 2.0, ma20 = 3.0), kLineLegendAt(maData, 1))
    }

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 10,
    ): Long = LocalDateTime(year, month, day, hour, 0).toInstant(timeZone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

    private fun kline(
        date: String,
        close: Double = 10.0,
        high: Double = 11.0,
        low: Double = 9.0,
    ): KLine =
        KLine(
            date = date,
            open = close,
            close = close,
            high = high,
            low = low,
            volume = 1000,
            turnover = 10000.0,
            amplitude = 1.0,
            changePercent = 0.0,
            changeAmount = 0.0,
            turnoverRate = 0.1,
        )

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
}
