package com.yoke.gainful.feature.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.theme.Surface2
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.ui.LineChart
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.feature.dashboard.generated.resources.Res
import gainful.feature.dashboard.generated.resources.holdings_trend
import gainful.feature.dashboard.generated.resources.no_trend_data
import gainful.feature.dashboard.generated.resources.today_badge
import gainful.feature.dashboard.generated.resources.trend_close
import gainful.feature.dashboard.generated.resources.trend_high
import gainful.feature.dashboard.generated.resources.trend_low
import org.jetbrains.compose.resources.stringResource

/** Smallest height that keeps the expanded trend chart at its 180dp minimum. */
internal val DashboardTrendCardMinHeight = 280.dp

@Composable
internal fun DashboardTrendCard(
    holdings: List<HoldingDisplay>,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val chartData = remember(holdings) { buildTrendData(holdings) }
    val last = chartData.lastOrNull()?.second ?: 0f
    val high = chartData.maxOfOrNull { it.second } ?: 0f
    val low = chartData.minOfOrNull { it.second } ?: 0f

    DashboardCard(
        modifier = modifier,
        fillContentHeight = expanded,
    ) {
        DashboardCardHeader(
            title = stringResource(Res.string.holdings_trend),
            trailing = { TodayBadge() },
        )

        if (chartData.size >= 2) {
            val chartColor = if (last >= 0) gainColor else lossColor
            val chartModifier =
                if (expanded) {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .heightIn(min = 180.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                }
            Box(modifier = chartModifier) {
                LineChart(
                    data = chartData,
                    modifier = Modifier.fillMaxSize(),
                    lineColor = chartColor,
                    showBaseline = true,
                    showGridLines = true,
                    gradientFill = true,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TrendRangeItem(
                    label = stringResource(Res.string.trend_high),
                    value = high.toDouble(),
                )
                TrendRangeItem(
                    label = stringResource(Res.string.trend_low),
                    value = low.toDouble(),
                )
                TrendRangeItem(
                    label = stringResource(Res.string.trend_close),
                    value = last.toDouble(),
                )
            }
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(if (expanded) Modifier.weight(1f).heightIn(min = 112.dp) else Modifier.height(112.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .background(Surface2.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.no_trend_data),
                    fontSize = 10.sp,
                    color = TextMuted,
                )
            }
        }
    }
}

@Composable
private fun TodayBadge() {
    DashboardHeaderPill {
        Text(
            text = stringResource(Res.string.today_badge),
            fontSize = 10.sp,
            color = TextSecondary,
        )
    }
}

@Composable
private fun TrendRangeItem(
    label: String,
    value: Double,
) {
    val color = if (value >= 0) gainColor else lossColor
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            fontSize = 8.5.sp,
            color = TextMuted,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = value.formatSigned(),
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = color,
        )
    }
}

/** Intraday market movement plus today's trade cash flows; dividends remain excluded. */
internal fun buildTrendData(holdings: List<HoldingDisplay>): List<Pair<Float, Float>> {
    val active = holdings.filter { it.trends.size >= 2 && it.preClose > 0.0 }
    if (active.isEmpty()) return emptyList()

    val times = active.flatMap { holding -> holding.trends.map { it.time } }.distinct().sorted()
    if (times.size < 2) return emptyList()

    val pricesByTime = active.map { holding -> holding.trends.associate { it.time to it.price } }
    val lastPrices = active.map { it.preClose }.toMutableList()

    return times.mapIndexed { index, time ->
        pricesByTime.forEachIndexed { stockIndex, prices ->
            prices[time]?.let { lastPrices[stockIndex] = it }
        }
        val pnl =
            active.indices.sumOf { stockIndex ->
                val holding = active[stockIndex]
                (lastPrices[stockIndex] - holding.preClose) * holding.quantity +
                    holding.preClose * (holding.todayBuyQuantity - holding.todaySellQuantity) +
                    holding.todaySellAmount - holding.todayBuyAmount
            }
        index.toFloat() to pnl.toFloat()
    }
}
