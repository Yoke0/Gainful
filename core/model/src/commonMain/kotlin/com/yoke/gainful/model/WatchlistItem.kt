package com.yoke.gainful.model

/**
 * A stock followed on the watchlist page, enriched with the latest cached quote.
 *
 * [quoteId] is the stable identity used for ordering/persistence; [code] is the display code.
 */
data class WatchlistItem(
    val quoteId: String,
    val code: String,
    val name: String,
    val pinYin: String = "",
    val price: Double = 0.0,
    val changeAmount: Double = 0.0,
    val changePercent: Double = 0.0,
    val preClose: Double = 0.0,
    val trends: List<StockTrend> = emptyList(),
    val hasQuote: Boolean = false,
    val isHolding: Boolean = false,
    val lastUpdated: Long = 0L,
    val followedAt: Long = 0L,
)
