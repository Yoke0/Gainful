package com.yoke.gainful.feature.holdings.detail.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.components.LoadingSpinner
import com.yoke.gainful.designsystem.theme.Blue
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.Purple
import com.yoke.gainful.feature.holdings.detail.StockDetailUiState
import com.yoke.gainful.model.ChartPeriod
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.ChartRangeStats
import com.yoke.gainful.ui.DailyPriceChart
import com.yoke.gainful.ui.KLineChart
import com.yoke.gainful.ui.KLineLegend
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.core.designsystem.generated.resources.ic_check
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.buy
import gainful.feature.holdings.generated.resources.chart_daily
import gainful.feature.holdings.generated.resources.chart_min_1
import gainful.feature.holdings.generated.resources.chart_min_15
import gainful.feature.holdings.generated.resources.chart_min_30
import gainful.feature.holdings.generated.resources.chart_min_5
import gainful.feature.holdings.generated.resources.chart_min_60
import gainful.feature.holdings.generated.resources.chart_monthly
import gainful.feature.holdings.generated.resources.chart_trends
import gainful.feature.holdings.generated.resources.chart_trends_5d
import gainful.feature.holdings.generated.resources.chart_weekly
import gainful.feature.holdings.generated.resources.close_price
import gainful.feature.holdings.generated.resources.minutes_suffix
import gainful.feature.holdings.generated.resources.no_data
import gainful.feature.holdings.generated.resources.range_change
import gainful.feature.holdings.generated.resources.range_high
import gainful.feature.holdings.generated.resources.range_low
import gainful.feature.holdings.generated.resources.sell
import gainful.feature.holdings.generated.resources.trend
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun ChartPeriod.localizedLabel(): String =
    when (this) {
        ChartPeriod.TRENDS -> stringResource(Res.string.chart_trends)
        ChartPeriod.TRENDS_5D -> stringResource(Res.string.chart_trends_5d)
        ChartPeriod.DAILY -> stringResource(Res.string.chart_daily)
        ChartPeriod.WEEKLY -> stringResource(Res.string.chart_weekly)
        ChartPeriod.MONTHLY -> stringResource(Res.string.chart_monthly)
        ChartPeriod.MIN_1 -> stringResource(Res.string.chart_min_1)
        ChartPeriod.MIN_5 -> stringResource(Res.string.chart_min_5)
        ChartPeriod.MIN_15 -> stringResource(Res.string.chart_min_15)
        ChartPeriod.MIN_30 -> stringResource(Res.string.chart_min_30)
        ChartPeriod.MIN_60 -> stringResource(Res.string.chart_min_60)
    }

@Composable
internal fun StockChartCard(
    state: StockDetailUiState.Success,
    onPeriodSelected: (ChartPeriod) -> Unit,
    onTradeClick: (String) -> Unit,
) {
    BoxWithConstraints(
        modifier =
            Modifier
                .detailCard()
                .padding(16.dp),
    ) {
        val chartHeight = if (maxWidth < 520.dp) 268.dp else 280.dp
        var stats by remember(state.selectedPeriod, state.kLines) { mutableStateOf<ChartRangeStats?>(null) }
        var kLineLegend by remember(state.selectedPeriod, state.kLines) { mutableStateOf(KLineLegend()) }
        val hasBuySell = state.transactions.any { it.type == TransactionType.BUY || it.type == TransactionType.SELL }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle(stringResource(Res.string.trend))
                PeriodTabs(selectedPeriod = state.selectedPeriod, onPeriodSelected = onPeriodSelected)
            }

            val currentStats = stats
            if (currentStats != null) {
                Spacer(modifier = Modifier.height(8.dp))
                RangeStatsRow(currentStats)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.selectedPeriod == ChartPeriod.DAILY) {
                    DailyLegend(showTrades = hasBuySell)
                } else {
                    KLineLegendRow(legend = kLineLegend)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(chartHeight),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    state.isChartLoading -> {
                        LoadingSpinner()
                    }

                    state.kLines.isEmpty() -> {
                        Text(
                            text = stringResource(Res.string.no_data),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    state.selectedPeriod == ChartPeriod.DAILY -> {
                        DailyPriceChart(
                            kLines = state.kLines,
                            transactions = state.transactions,
                            timeZone = state.time.timeZone,
                            modifier = Modifier.fillMaxSize(),
                            onVisibleStatsChanged = { stats = it },
                            onTradeClick = onTradeClick,
                        )
                    }

                    else -> {
                        KLineChart(
                            kLines = state.kLines,
                            modifier = Modifier.fillMaxSize(),
                            onVisibleRangeChanged = { stats = it },
                            onLegendChanged = { kLineLegend = it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodTabs(
    selectedPeriod: ChartPeriod,
    onPeriodSelected: (ChartPeriod) -> Unit,
) {
    var minutesExpanded by remember { mutableStateOf(false) }
    val isMinuteSelected = selectedPeriod.klt != null && selectedPeriod.klt in 1..60

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(ChartPeriod.DAILY, ChartPeriod.WEEKLY, ChartPeriod.MONTHLY).forEach { period ->
            val isActive = period == selectedPeriod
            PeriodTab(
                label = period.localizedLabel(),
                isActive = isActive,
                onClick = {
                    minutesExpanded = false
                    onPeriodSelected(period)
                },
            )
        }
        Box {
            PeriodTab(
                label =
                    if (isMinuteSelected && !minutesExpanded) {
                        selectedPeriod.localizedLabel()
                    } else {
                        stringResource(Res.string.minutes_suffix)
                    },
                isActive = isMinuteSelected || minutesExpanded,
                onClick = { minutesExpanded = !minutesExpanded },
                showChevron = true,
                chevronUp = minutesExpanded,
            )
            DropdownMenu(
                expanded = minutesExpanded,
                onDismissRequest = { minutesExpanded = false },
                modifier =
                    Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
            ) {
                listOf(ChartPeriod.MIN_1, ChartPeriod.MIN_5, ChartPeriod.MIN_15, ChartPeriod.MIN_30, ChartPeriod.MIN_60)
                    .forEach { period ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = period.localizedLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    color =
                                        if (selectedPeriod == period) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                            onClick = {
                                minutesExpanded = false
                                onPeriodSelected(period)
                            },
                            trailingIcon =
                                if (selectedPeriod == period) {
                                    {
                                        Icon(
                                            painter = painterResource(DsRes.drawable.ic_check),
                                            contentDescription = null,
                                            modifier = Modifier.size(11.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                } else {
                                    null
                                },
                        )
                    }
            }
        }
    }
}

@Composable
private fun PeriodTab(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    showChevron: Boolean = false,
    chevronUp: Boolean = false,
) {
    val shape = CircleShape
    val contentColor =
        if (isActive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    Row(
        modifier =
            Modifier
                .clip(shape)
                .border(
                    width = 1.dp,
                    color =
                        if (isActive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    shape = shape,
                )
                .background(
                    if (isActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.4f)
                    },
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
        )
        if (showChevron) {
            Canvas(modifier = Modifier.size(5.dp).rotate(if (chevronUp) 180f else 0f)) {
                drawPath(
                    path =
                        Path().apply {
                            moveTo(0f, 0f)
                            lineTo(size.width / 2f, size.height)
                            lineTo(size.width, 0f)
                        },
                    color = contentColor,
                    style = Stroke(width = 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

@Composable
private fun RangeStatsRow(stats: ChartRangeStats) {
    val changeColor = if (stats.changePercent >= 0) gainColor else lossColor
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(Res.string.range_change, "${stats.changePercent.formatSigned()}%"),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = changeColor,
            maxLines = 1,
        )
        Text(text = "·", fontSize = 9.sp, color = muted)
        Text(
            text = stringResource(Res.string.range_high, stats.high.formatLocalized()),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            color = muted,
            maxLines = 1,
        )
        Text(text = "·", fontSize = 9.sp, color = muted)
        Text(
            text = stringResource(Res.string.range_low, stats.low.formatLocalized()),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            color = muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun DailyLegend(showTrades: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(modifier = Modifier.width(14.dp).height(2.dp).clip(RoundedCornerShape(2.dp)).background(Gold))
            Text(
                text = stringResource(Res.string.close_price),
                fontSize = 9.sp,
                lineHeight = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showTrades) {
            LegendDot(color = gainColor, label = stringResource(Res.string.buy))
            LegendDot(color = lossColor, label = stringResource(Res.string.sell))
        }
    }
}

@Composable
private fun KLineLegendRow(legend: KLineLegend) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KLineLegendItem(label = "MA5", value = legend.ma5, color = Gold)
        KLineLegendItem(label = "MA10", value = legend.ma10, color = Blue)
        KLineLegendItem(label = "MA20", value = legend.ma20, color = Purple)
    }
}

@Composable
private fun KLineLegendItem(
    label: String,
    value: Double?,
    color: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .width(9.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color),
        )
        Text(
            text = label,
            fontSize = 8.5.sp,
            lineHeight = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = color,
        )
        Text(
            text = value?.formatLocalized(2) ?: "--",
            fontSize = 8.5.sp,
            lineHeight = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LegendDot(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color),
        )
        Text(
            text = label,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
