package com.yoke.gainful.feature.dashboard

import com.yoke.gainful.feature.dashboard.components.buildTrendData
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.StockTrend
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DashboardTrendDataTest {
    @Test
    fun buyDayClosingTrendMatchesDayPnlIncludingExecutionCostAndFees() {
        val holding =
            holding().copy(
                quantity = 150.0,
                todayBuyQuantity = 50.0,
                todayBuyAmount = 555.0,
            )

        val data = buildTrendData(listOf(holding))
        assertEquals(holding.dayPnl.toFloat(), data.last().second)
        assertEquals(245f, data.last().second)
    }

    @Test
    fun sellDayClosingTrendMatchesDayPnlIncludingExecutionProceedsAndFees() {
        val holding =
            holding().copy(
                quantity = 50.0,
                todaySellQuantity = 50.0,
                todaySellAmount = 545.0,
            )

        val data = buildTrendData(listOf(holding))
        assertEquals(holding.dayPnl.toFloat(), data.last().second)
        assertEquals(145f, data.last().second)
    }

    @Test
    fun dividendsDoNotChangeTheTrend() {
        val holding = holding()
        assertEquals(
            buildTrendData(listOf(holding)),
            buildTrendData(listOf(holding.copy(todayDividendAmount = 50.0))),
        )
    }

    @Test
    fun sparseTrendsCarryForwardTheLastKnownPrice() {
        val first =
            holding().copy(
                quantity = 10.0,
                trends = listOf(StockTrend("09:30", 11.0), StockTrend("09:32", 12.0)),
            )
        val second =
            holding().copy(
                quantity = 20.0,
                trends = listOf(StockTrend("09:31", 11.0), StockTrend("09:32", 12.0)),
            )

        assertEquals(listOf(10f, 30f, 60f), buildTrendData(listOf(first, second)).map { it.second })
    }

    @Test
    fun missingOrSinglePointTrendsRemainEmpty() {
        assertTrue(buildTrendData(emptyList()).isEmpty())
        assertTrue(buildTrendData(listOf(holding().copy(trends = emptyList()))).isEmpty())
        assertTrue(buildTrendData(listOf(holding().copy(trends = listOf(StockTrend("09:30", 12.0))))).isEmpty())
    }

    private fun holding() =
        HoldingDisplay(
            id = "600000",
            assetId = "600000",
            code = "600000",
            name = "Test Stock",
            quantity = 100.0,
            averageCost = 10.0,
            currentPrice = 12.0,
            preClose = 10.0,
            changePercent = 20.0,
            changeAmount = 2.0,
            trends = listOf(StockTrend("09:30", 11.0), StockTrend("15:00", 12.0)),
            quoteId = "quote",
        )
}
