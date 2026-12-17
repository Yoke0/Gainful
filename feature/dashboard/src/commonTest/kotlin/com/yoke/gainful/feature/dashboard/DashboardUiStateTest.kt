package com.yoke.gainful.feature.dashboard

import com.yoke.gainful.common.time.TimeSnapshot
import com.yoke.gainful.model.HoldingDisplay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DashboardUiStateTest {
    private val time = TimeSnapshot(today = LocalDate(2026, 12, 10), timeZone = TimeZone.UTC)

    @Test
    fun totalCostIsNetInvestedCapitalFromCashflows() {
        val state =
            DashboardUiState(
                time = time,
                holdings =
                    listOf(
                        holding(
                            quantity = 100.0,
                            currentPrice = 12.0,
                            totalBuys = 1_000.0,
                        ),
                    ),
                totalBuys = 1_000.0,
            )

        assertEquals(1_000.0, state.totalCost)
        assertEquals(1_200.0, state.totalMarketValue)
        assertEquals(200.0, state.totalGain)
        assertEquals(1_000.0, state.holdings.single().totalCost)
    }

    @Test
    fun totalCostIncludesRealizedCashflowsFromClosedPositions() {
        // Closed position: bought 1_000, sold 1_100 (quantity back to 0, not in holdings).
        // Open position: bought 1_000, now worth 1_200.
        val state =
            DashboardUiState(
                time = time,
                holdings =
                    listOf(
                        holding(
                            quantity = 100.0,
                            currentPrice = 12.0,
                            totalBuys = 1_000.0,
                        ),
                    ),
                totalBuys = 2_000.0,
                totalSells = 1_100.0,
            )

        assertEquals(1_200.0, state.totalMarketValue)
        assertEquals(300.0, state.totalGain)
        assertEquals(900.0, state.totalCost)
    }

    @Test
    fun totalCostAggregatesAllHoldingsAndCashflows() {
        val state =
            DashboardUiState(
                time = time,
                holdings =
                    listOf(
                        holding(
                            quantity = 100.0,
                            currentPrice = 12.0,
                            totalBuys = 1_000.0,
                        ),
                        holding(
                            id = "600519",
                            assetId = "600519",
                            code = "600519",
                            quantity = 10.0,
                            currentPrice = 1_500.0,
                            totalBuys = 12_000.0,
                            totalSells = 3_000.0,
                            totalDividends = 200.0,
                        ),
                    ),
                totalBuys = 13_000.0,
                totalSells = 3_000.0,
                totalDividends = 200.0,
            )

        assertEquals(16_200.0, state.totalMarketValue)
        assertEquals(6_400.0, state.totalGain)
        assertEquals(9_800.0, state.totalCost)
    }

    @Test
    fun portfolioMetricsMatchHistoricalDefinition() {
        val state =
            DashboardUiState(
                time = time,
                holdings =
                    listOf(
                        holding(
                            quantity = 100.0,
                            currentPrice = 12.0,
                            totalBuys = 1_000.0,
                            changeAmount = 1.0,
                            quoteId = "quote",
                        ),
                    ),
                totalBuys = 1_000.0,
            )

        assertEquals(100.0, state.dayPnl)
        assertEquals(1_200.0, state.totalMarketValue)
        assertEquals(9.09, state.dayPnlPercent, 0.01)
        assertEquals(200.0, state.totalGain)
        assertEquals(20.0, state.totalGainPercent, 0.01)
        assertTrue(state.hasPortfolioData)
    }

    @Test
    fun historicalPnlIncludesClosedPositionsWithoutOpenHoldings() {
        // Only a closed position remains: bought 1_000, sold 1_100. The dashboard still has
        // portfolio data and reports the realised gain as historical P&L.
        val state = DashboardUiState(time = time, totalBuys = 1_000.0, totalSells = 1_100.0)

        assertEquals(0.0, state.totalMarketValue)
        assertEquals(100.0, state.totalGain)
        assertEquals(10.0, state.totalGainPercent, 0.01)
        assertTrue(state.hasPortfolioData)
    }

    @Test
    fun emptyStateHasNoPortfolioData() {
        assertFalse(DashboardUiState(time = time).hasPortfolioData)
    }

    @Test
    fun cashflowsWithoutOpenHoldingsStillCountAsPortfolioData() {
        assertTrue(DashboardUiState(time = time, totalBuys = 1_000.0, totalSells = 1_200.0).hasPortfolioData)
    }

    private fun holding(
        id: String = "600000",
        assetId: String = "600000",
        code: String = "600000",
        quantity: Double,
        currentPrice: Double,
        totalBuys: Double,
        totalSells: Double = 0.0,
        totalDividends: Double = 0.0,
        changeAmount: Double = 0.0,
        quoteId: String = "",
    ) = HoldingDisplay(
        id = id,
        assetId = assetId,
        code = code,
        name = "Test Stock",
        quantity = quantity,
        averageCost = (totalBuys - totalSells - totalDividends) / quantity,
        currentPrice = currentPrice,
        preClose = currentPrice,
        changePercent = 0.0,
        changeAmount = changeAmount,
        totalBuys = totalBuys,
        totalSells = totalSells,
        totalDividends = totalDividends,
        quoteId = quoteId,
    )
}
