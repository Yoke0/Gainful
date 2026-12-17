package com.yoke.gainful.feature.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.ui.AutoSizeText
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

/** Reserves the 180dp expanded chart plus the two-line range footer used at large font scales. */
internal val DashboardTrendCardMinHeight = 300.dp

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
            Spacer(modifier = Modifier.height(8.dp))
            val highLabel = stringResource(Res.string.trend_high)
            val lowLabel = stringResource(Res.string.trend_low)
            val closeLabel = stringResource(Res.string.trend_close)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val columnWidthPx = constraints.maxWidth / 3
                val stacked =
                    rememberTrendRangeStacked(
                        firstLabel = highLabel,
                        firstValue = high.toDouble(),
                        secondLabel = lowLabel,
                        secondValue = low.toDouble(),
                        thirdLabel = closeLabel,
                        thirdValue = last.toDouble(),
                        columnWidthPx = columnWidthPx,
                    )
                Row(modifier = Modifier.fillMaxWidth()) {
                    TrendRangeItem(
                        label = highLabel,
                        value = high.toDouble(),
                        stacked = stacked,
                        modifier = Modifier.weight(1f),
                        alignment = Alignment.CenterStart,
                    )
                    TrendRangeItem(
                        label = lowLabel,
                        value = low.toDouble(),
                        stacked = stacked,
                        modifier = Modifier.weight(1f),
                        alignment = Alignment.Center,
                    )
                    TrendRangeItem(
                        label = closeLabel,
                        value = last.toDouble(),
                        stacked = stacked,
                        modifier = Modifier.weight(1f),
                        alignment = Alignment.CenterEnd,
                    )
                }
            }
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(if (expanded) Modifier.weight(1f).heightIn(min = 112.dp) else Modifier.height(112.dp))
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.no_trend_data),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TrendRangeItem(
    label: String,
    value: Double,
    stacked: Boolean,
    modifier: Modifier = Modifier,
    alignment: Alignment,
) {
    val color = if (value >= 0) gainColor else lossColor
    if (stacked) {
        Column(
            modifier = modifier,
            horizontalAlignment = alignment.toHorizontalAlignment(),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            AutoSizeText(
                text = value.formatSigned(),
                maxFontSize = 11.sp,
                minFontSize = 7.sp,
                color = color,
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                textAlign = alignment.toTextAlign(),
            )
        }
    } else {
        Box(
            modifier = modifier,
            contentAlignment = alignment,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = value.formatSigned(),
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * The range footer keeps label and value on one line while every column fits. At large font
 * scales the labels move above their values so the numbers never wrap or get clipped.
 */
@Composable
private fun rememberTrendRangeStacked(
    firstLabel: String,
    firstValue: Double,
    secondLabel: String,
    secondValue: Double,
    thirdLabel: String,
    thirdValue: Double,
    columnWidthPx: Int,
): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val gapPx = with(density) { 4.dp.roundToPx() }
    val labelStyle = MaterialTheme.typography.labelSmall
    val valueStyle =
        MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
    return remember(
        firstLabel,
        firstValue,
        secondLabel,
        secondValue,
        thirdLabel,
        thirdValue,
        columnWidthPx,
        gapPx,
        measurer,
        labelStyle,
        valueStyle,
    ) {
        listOf(
            firstLabel to firstValue,
            secondLabel to secondValue,
            thirdLabel to thirdValue,
        ).any { (label, value) ->
            measurer.rangeOverflows(label, value, columnWidthPx, gapPx, labelStyle, valueStyle)
        }
    }
}

private fun TextMeasurer.rangeOverflows(
    label: String,
    value: Double,
    availableWidthPx: Int,
    gapPx: Int,
    labelStyle: TextStyle,
    valueStyle: TextStyle,
): Boolean {
    val labelWidth = measure(label, labelStyle, maxLines = 1, softWrap = false).size.width
    val valueWidth =
        measure(
            text = value.formatSigned(),
            style = valueStyle,
            maxLines = 1,
            softWrap = false,
        ).size.width
    return labelWidth + gapPx + valueWidth > availableWidthPx
}

private fun Alignment.toHorizontalAlignment(): Alignment.Horizontal =
    when (this) {
        Alignment.CenterStart -> Alignment.Start
        Alignment.CenterEnd -> Alignment.End
        else -> Alignment.CenterHorizontally
    }

private fun Alignment.toTextAlign(): TextAlign =
    when (this) {
        Alignment.CenterStart -> TextAlign.Start
        Alignment.CenterEnd -> TextAlign.End
        else -> TextAlign.Center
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
