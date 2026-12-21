package com.yoke.gainful.feature.holdings.detail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.LoadingSpinner
import com.yoke.gainful.feature.holdings.detail.DailyChartView
import com.yoke.gainful.feature.holdings.detail.StockDetailUiState
import com.yoke.gainful.model.ChartPeriod
import com.yoke.gainful.ui.ChartPlaceholder
import com.yoke.gainful.ui.DailyPriceChart
import com.yoke.gainful.ui.KLineChart
import gainful.core.designsystem.generated.resources.ic_check
import gainful.core.designsystem.generated.resources.ic_chevron_down
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.chart_daily
import gainful.feature.holdings.generated.resources.chart_daily_k
import gainful.feature.holdings.generated.resources.chart_min_1
import gainful.feature.holdings.generated.resources.chart_min_15
import gainful.feature.holdings.generated.resources.chart_min_30
import gainful.feature.holdings.generated.resources.chart_min_5
import gainful.feature.holdings.generated.resources.chart_min_60
import gainful.feature.holdings.generated.resources.chart_monthly
import gainful.feature.holdings.generated.resources.chart_trends
import gainful.feature.holdings.generated.resources.chart_trends_5d
import gainful.feature.holdings.generated.resources.chart_weekly
import gainful.feature.holdings.generated.resources.minutes_suffix
import gainful.feature.holdings.generated.resources.no_data
import gainful.feature.holdings.generated.resources.trend
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

private const val CHART_LOADING_DELAY_MS = 200L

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
    onDailyChartSelected: (DailyChartView) -> Unit,
    onTradeClick: (String) -> Unit,
) {
    BoxWithConstraints(
        modifier =
            Modifier
                .detailCard()
                .padding(16.dp),
    ) {
        val chartHeight = if (maxWidth < 520.dp) 268.dp else 280.dp
        val showDailyLine = state.selectedPeriod == ChartPeriod.DAILY && state.dailyChartView == DailyChartView.LINE
        val hasChartData = state.kLines.isNotEmpty()
        val isWaitingForChart = !hasChartData && state.isChartLoading
        var showChartLoading by remember { mutableStateOf(false) }

        // Keep cached bars on screen while refreshing. Delay the placeholder so a fast response
        // never flashes a spinner.
        LaunchedEffect(isWaitingForChart, state.selectedPeriod) {
            if (!isWaitingForChart) {
                showChartLoading = false
            } else if (!showChartLoading) {
                delay(CHART_LOADING_DELAY_MS)
                showChartLoading = true
            }
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle(stringResource(Res.string.trend))
                PeriodTabs(
                    selectedPeriod = state.selectedPeriod,
                    dailyChartView = state.dailyChartView,
                    onPeriodSelected = onPeriodSelected,
                    onDailyChartSelected = onDailyChartSelected,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            when {
                hasChartData -> {
                    if (showDailyLine) {
                        DailyPriceChart(
                            kLines = state.kLines,
                            transactions = state.transactions,
                            modifier = Modifier.fillMaxWidth(),
                            plotHeight = chartHeight,
                            onTradeClick = onTradeClick,
                        )
                    } else {
                        KLineChart(
                            kLines = state.kLines,
                            modifier = Modifier.fillMaxWidth(),
                            plotHeight = chartHeight,
                        )
                    }
                }

                isWaitingForChart -> {
                    ChartPlaceholder(
                        plotHeight = chartHeight,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (showChartLoading) {
                            LoadingSpinner()
                        }
                    }
                }

                else -> {
                    ChartPlaceholder(
                        plotHeight = chartHeight,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(Res.string.no_data),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    dailyChartView: DailyChartView,
    onPeriodSelected: (ChartPeriod) -> Unit,
    onDailyChartSelected: (DailyChartView) -> Unit,
) {
    var minutesExpanded by remember { mutableStateOf(false) }
    val isMinuteSelected = selectedPeriod.klt != null && selectedPeriod.klt in 1..60
    val isDailySelected = selectedPeriod == ChartPeriod.DAILY

    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PeriodTab(
            label = stringResource(Res.string.chart_daily),
            isActive = isDailySelected && dailyChartView == DailyChartView.LINE,
            onClick = {
                minutesExpanded = false
                onDailyChartSelected(DailyChartView.LINE)
            },
        )
        PeriodTab(
            label = stringResource(Res.string.chart_daily_k),
            isActive = isDailySelected && dailyChartView == DailyChartView.CANDLE,
            onClick = {
                minutesExpanded = false
                onDailyChartSelected(DailyChartView.CANDLE)
            },
        )
        listOf(ChartPeriod.WEEKLY, ChartPeriod.MONTHLY).forEach { period ->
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
            Icon(
                painter = painterResource(DsRes.drawable.ic_chevron_down),
                contentDescription = null,
                modifier = Modifier.size(10.dp).rotate(if (chevronUp) 180f else 0f),
                tint = contentColor,
            )
        }
    }
}
