package com.yoke.gainful.feature.dashboard

import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.PnlData
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.model.StockPnlDetail
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

data class DashboardUiState(
    val isLoading: Boolean = false,
    val holdings: List<HoldingDisplay> = emptyList(),
    val holdingDailyPnl: Map<String, List<Double>> = emptyMap(),
    val totalBuys: Double = 0.0,
    val totalSells: Double = 0.0,
    val totalDividends: Double = 0.0,
    val selectedPnlPeriod: PnlPeriodType = PnlPeriodType.DAY,
    val pnlYear: Int = 0,
    val pnlMonth: Int = 0,
    val pnlData: PnlData? = null,
    val selectedPnlDate: LocalDate? = null,
    val selectedPnlEndDate: LocalDate? = null,
    val stockPnlDetails: List<StockPnlDetail> = emptyList(),
    val firstTransactionYear: Int = 2023,
    val firstTransactionMonth: Int = 8,
    val firstTransactionDate: LocalDate? = null,
    val isNonTradingDay: Boolean = false,
) {
    val totalMarketValue: Double get() = holdings.sumOf { it.totalMarketValue }

    /** Net invested capital: buys minus sells and dividends across all transactions. */
    val totalCost: Double get() = totalBuys - totalSells - totalDividends

    /** Whole-portfolio P&L, including realised gains from positions that are already closed. */
    val totalGain: Double get() = totalMarketValue - totalCost
    val totalGainPercent: Double get() = if (totalBuys > 0) (totalGain / totalBuys) * 100 else 0.0

    val dayPnl: Double get() = holdings.sumOf { it.dayPnl }
    val dayPnlPercent: Double
        get() {
            val previousValue = totalMarketValue - dayPnl
            return if (previousValue > 0) (dayPnl / previousValue) * 100 else 0.0
        }

    /** Cash-flow P&L of assets with open positions, matching the holdings overview. */
    val holdingsPnl: Double get() = holdings.sumOf { it.totalGain }
    val holdingsPnlPercent: Double
        get() {
            val cost = holdings.sumOf { it.totalBuys }
            return if (cost > 0) (holdingsPnl / cost) * 100 else 0.0
        }

    val hasPortfolioData: Boolean
        get() = holdings.isNotEmpty() || totalBuys > 0.0 || totalSells > 0.0 || totalDividends > 0.0

    companion object {
        fun now(): DashboardUiState {
            val date = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            return DashboardUiState(pnlYear = date.year, pnlMonth = date.month.ordinal + 1)
        }
    }
}
