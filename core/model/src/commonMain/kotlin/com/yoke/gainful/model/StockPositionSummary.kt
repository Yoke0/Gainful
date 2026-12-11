package com.yoke.gainful.model

/**
 * Aggregated position and cash-flow figures for a single stock.
 *
 * [averageCost] is the diluted cost used while a position is open:
 * `(totalBuys - totalSells - totalDividends) / quantity`.
 * [buyAveragePrice] is the gross average buy price used once the position is closed.
 */
data class StockPositionSummary(
    val status: StockPositionStatus = StockPositionStatus.NONE,
    val quantity: Double = 0.0,
    val averageCost: Double = 0.0,
    val boughtQuantity: Double = 0.0,
    val soldQuantity: Double = 0.0,
    val buyAveragePrice: Double = 0.0,
    val totalBuys: Double = 0.0,
    val totalSells: Double = 0.0,
    val totalDividends: Double = 0.0,
    val lastSellPrice: Double = 0.0,
    val lastSellDate: Long = 0L,
    val todayBuyQuantity: Double = 0.0,
    val todaySellQuantity: Double = 0.0,
    val todayBuyAmount: Double = 0.0,
    val todaySellAmount: Double = 0.0,
) {
    val realizedGain: Double
        get() = -totalBuys + totalSells + totalDividends

    val realizedGainPercent: Double
        get() = if (totalBuys > 0.0) realizedGain / totalBuys * 100 else 0.0
}
