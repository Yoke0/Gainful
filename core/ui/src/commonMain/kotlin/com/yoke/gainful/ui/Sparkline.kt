package com.yoke.gainful.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.yoke.gainful.model.StockTrend

/**
 * Small intraday sparkline showing the percentage change against the previous close.
 *
 * Reused by the holdings cards and the watchlist rows.
 */
@Composable
fun Sparkline(
    trends: List<StockTrend>,
    preClose: Double,
    modifier: Modifier = Modifier,
    strokeColor: Color = gainColor,
    gradientFill: Boolean = false,
) {
    val data =
        remember(trends, preClose) {
            val prices = trends.map { it.price }
            if (prices.size >= 2 && preClose > 0) {
                prices.mapIndexed { index, price ->
                    index.toFloat() to ((price - preClose) / preClose * 100).toFloat()
                }
            } else {
                emptyList()
            }
        }

    LineChart(
        data = data,
        modifier = modifier,
        lineColor = strokeColor,
        showBaseline = true,
        baselineY = 0f,
        gradientFill = gradientFill,
    )
}
