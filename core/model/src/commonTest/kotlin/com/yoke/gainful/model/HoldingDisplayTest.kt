package com.yoke.gainful.model

import kotlin.test.Test
import kotlin.test.assertEquals

class HoldingDisplayTest {
    @Test
    fun unchangedPositionUsesMarketMovement() {
        assertEquals(200.0, holding(quantity = 100.0).dayPnl)
    }

    @Test
    fun sameDayBuyAtLatestPriceLosesOnlyEmbeddedFee() {
        val holding = holding(quantity = 100.0).copy(todayBuyQuantity = 100.0, todayBuyAmount = 1205.0)
        assertEquals(-5.0, holding.dayPnl)
    }

    @Test
    fun partialSaleIncludesRealizedExecutionPnlAndFee() {
        val holding = holding(quantity = 60.0).copy(todaySellQuantity = 40.0, todaySellAmount = 435.0)
        // Remaining position: (12 - 10) * 60; sold position: (11 - 10) * 40 - 5.
        assertEquals(155.0, holding.dayPnl)
    }

    @Test
    fun mixedTradesExcludeDividendsFromDailyPnl() {
        val holding =
            holding(quantity = 70.0).copy(
                todayBuyQuantity = 20.0,
                todaySellQuantity = 50.0,
                todayBuyAmount = 223.0,
                todaySellAmount = 647.0,
                todayDividendAmount = 10.0,
            )
        // 50 old shares * 2 + BUY (12 - 11) * 20 - 3 + SELL (13 - 10) * 50 - 3.
        assertEquals(264.0, holding.dayPnl)
        assertEquals(holding.copy(todayDividendAmount = 0.0).dayPnl, holding.dayPnl)
    }

    @Test
    fun dividendsRemainInCumulativeCashFlowButNotDailyPnl() {
        val holding =
            holding(quantity = 100.0).copy(
                averageCost = 9.5,
                totalBuys = 1000.0,
                totalDividends = 50.0,
                todayDividendAmount = 50.0,
            )

        assertEquals(50.0, holding.todayDividendAmount)
        assertEquals(200.0, holding.dayPnl)
        assertEquals(950.0, holding.totalCost)
        assertEquals(250.0, holding.totalGain)
    }

    @Test
    fun dividendOnlyOnUnchangedQuoteHasZeroDailyPnl() {
        val holding =
            holding(quantity = 100.0).copy(
                currentPrice = 10.0,
                changeAmount = 0.0,
                todayDividendAmount = 50.0,
            )

        assertEquals(0.0, holding.dayPnl)
    }

    @Test
    fun unavailableQuoteDoesNotTurnCashFlowsIntoFalseLosses() {
        val holding =
            holding(quantity = 100.0).copy(
                currentPrice = 0.0,
                preClose = 0.0,
                changeAmount = 0.0,
                todayBuyQuantity = 100.0,
                todayBuyAmount = 1205.0,
            )
        assertEquals(0.0, holding.dayPnl)
    }

    private fun holding(quantity: Double) =
        HoldingDisplay(
            id = "a",
            assetId = "a",
            code = "a",
            name = "A",
            quoteId = "q",
            quantity = quantity,
            averageCost = 10.0,
            currentPrice = 12.0,
            preClose = 10.0,
            changePercent = 20.0,
            changeAmount = 2.0,
        )
}
