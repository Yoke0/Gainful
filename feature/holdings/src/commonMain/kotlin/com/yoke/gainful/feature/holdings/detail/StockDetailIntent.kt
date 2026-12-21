package com.yoke.gainful.feature.holdings.detail

import com.yoke.gainful.model.ChartPeriod

sealed interface StockDetailIntent {
    data object LoadData : StockDetailIntent

    data object Retry : StockDetailIntent

    data class SelectPeriod(val period: ChartPeriod) : StockDetailIntent

    data class SelectDailyChart(val view: DailyChartView) : StockDetailIntent

    data class SelectTradeFilter(val filter: TradeFilter) : StockDetailIntent

    data class ToggleTradeExpanded(val transactionId: String) : StockDetailIntent

    data class HighlightTrade(val transactionId: String) : StockDetailIntent

    data object ConsumeTradeHighlight : StockDetailIntent
}
