package com.yoke.gainful.model

data class ClosedPosition(
    val assetId: String,
    val code: String,
    val name: String,
    val pinYin: String = "",
    val lastSellPrice: Double,
    val lastSellDate: Long,
    val totalBuys: Double,
    val totalSells: Double,
    val totalDividends: Double,
    val quoteId: String = "",
    val quantity: Double = 0.0,
    val averageCost: Double = 0.0,
    val currentPrice: Double = 0.0,
    val preClose: Double = 0.0,
    val changePercent: Double = 0.0,
    val changeAmount: Double = 0.0,
    val trends: List<StockTrend> = emptyList(),
) {
    val realizedGain: Double
        get() = -totalBuys + totalSells + totalDividends

    val realizedGainPercent: Double
        get() = if (totalBuys > 0) (realizedGain / totalBuys) * 100 else 0.0

    val hasQuote: Boolean
        get() = quoteId.isNotBlank() && currentPrice > 0.0
}
