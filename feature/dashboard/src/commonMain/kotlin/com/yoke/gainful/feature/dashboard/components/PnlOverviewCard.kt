package com.yoke.gainful.feature.dashboard.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.common.extensions.pad2
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDim
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.feature.dashboard.DashboardIntent
import com.yoke.gainful.feature.dashboard.DashboardUiState
import com.yoke.gainful.model.PnlCell
import com.yoke.gainful.model.PnlPeriod
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.ui.AutoSizeText
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.gainDimColor
import com.yoke.gainful.ui.lossColor
import com.yoke.gainful.ui.lossDimColor
import gainful.core.designsystem.generated.resources.ic_chevron_left
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.feature.dashboard.generated.resources.Res
import gainful.feature.dashboard.generated.resources.no_transactions
import gainful.feature.dashboard.generated.resources.pnl_day_label
import gainful.feature.dashboard.generated.resources.pnl_details
import gainful.feature.dashboard.generated.resources.pnl_month_label
import gainful.feature.dashboard.generated.resources.pnl_next_period
import gainful.feature.dashboard.generated.resources.pnl_no_data_marker
import gainful.feature.dashboard.generated.resources.pnl_overview
import gainful.feature.dashboard.generated.resources.pnl_period_day
import gainful.feature.dashboard.generated.resources.pnl_period_month
import gainful.feature.dashboard.generated.resources.pnl_period_week
import gainful.feature.dashboard.generated.resources.pnl_period_year
import gainful.feature.dashboard.generated.resources.pnl_previous_period
import gainful.feature.dashboard.generated.resources.pnl_total_period_label
import gainful.feature.dashboard.generated.resources.pnl_week_cell_label
import gainful.feature.dashboard.generated.resources.pnl_weekend_marker
import gainful.feature.dashboard.generated.resources.pnl_year_cell_first_label
import gainful.feature.dashboard.generated.resources.pnl_year_cell_label
import gainful.feature.dashboard.generated.resources.pnl_year_label
import gainful.feature.dashboard.generated.resources.pnl_year_month_label
import gainful.feature.dashboard.generated.resources.weekday_fri
import gainful.feature.dashboard.generated.resources.weekday_mon
import gainful.feature.dashboard.generated.resources.weekday_sat
import gainful.feature.dashboard.generated.resources.weekday_sun
import gainful.feature.dashboard.generated.resources.weekday_thu
import gainful.feature.dashboard.generated.resources.weekday_tue
import gainful.feature.dashboard.generated.resources.weekday_wed
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun PnlOverviewCard(
    uiState: DashboardUiState,
    expanded: Boolean,
    onIntent: (DashboardIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pnlData = uiState.pnlData
    val period = pnlData?.period

    DashboardCard(modifier = modifier) {
        DashboardCardHeader(title = stringResource(Res.string.pnl_overview))

        PnlPeriodTabs(
            selectedPeriod = uiState.selectedPnlPeriod,
            onPeriodSelected = { onIntent(DashboardIntent.SelectPnlPeriod(it)) },
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (uiState.selectedPnlPeriod == PnlPeriodType.YEAR) {
            PnlPeriodLabel(
                label =
                    stringResource(
                        Res.string.pnl_total_period_label,
                        uiState.firstTransactionYear,
                        uiState.firstTransactionMonth.pad2(),
                    ),
            )
        } else {
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val isCurrentPeriod =
                when (uiState.selectedPnlPeriod) {
                    PnlPeriodType.DAY, PnlPeriodType.WEEK -> {
                        uiState.pnlYear == today.year && uiState.pnlMonth == today.month.ordinal + 1
                    }

                    PnlPeriodType.MONTH -> {
                        uiState.pnlYear == today.year
                    }

                    PnlPeriodType.YEAR -> {
                        true
                    }
                }
            val isFirstPeriod =
                when (uiState.selectedPnlPeriod) {
                    PnlPeriodType.DAY, PnlPeriodType.WEEK -> {
                        uiState.pnlYear == uiState.firstTransactionYear && uiState.pnlMonth == uiState.firstTransactionMonth
                    }

                    PnlPeriodType.MONTH -> {
                        uiState.pnlYear == uiState.firstTransactionYear
                    }

                    PnlPeriodType.YEAR -> {
                        true
                    }
                }
            PnlPeriodNavigation(
                periodLabel = periodNavLabel(period, uiState.selectedPnlPeriod),
                showPrevious = !isFirstPeriod,
                showNext = !isCurrentPeriod,
                onNavigate = { direction -> onIntent(DashboardIntent.NavigatePnlPeriod(direction)) },
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (!uiState.hasPortfolioData) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.no_transactions),
                    fontSize = 10.sp,
                    color = TextMuted,
                )
            }
        } else if (pnlData != null) {
            val columns =
                when (uiState.selectedPnlPeriod) {
                    PnlPeriodType.DAY -> 7
                    PnlPeriodType.WEEK -> if (expanded) 4 else 3
                    PnlPeriodType.MONTH -> if (expanded) 6 else 3
                    PnlPeriodType.YEAR -> if (expanded) 4 else 3
                }

            Column(modifier = Modifier.animateContentSize()) {
                if (uiState.selectedPnlPeriod == PnlPeriodType.DAY) {
                    WeekdayHeader()
                    Spacer(modifier = Modifier.height(5.dp))
                }

                PnlGrid(
                    cells = pnlData.cells,
                    columns = columns,
                    periodType = uiState.selectedPnlPeriod,
                    expanded = expanded,
                    firstYear = uiState.firstTransactionYear,
                    firstMonth = uiState.firstTransactionMonth,
                    onCellClick = { year, month, day, weekStartDay, weekEndDay ->
                        onIntent(
                            DashboardIntent.SelectPnlCell(
                                year = year,
                                month = month,
                                day = day,
                                periodType = uiState.selectedPnlPeriod,
                                weekStartDay = weekStartDay,
                                weekEndDay = weekEndDay,
                            ),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun PnlPeriodTabs(
    selectedPeriod: PnlPeriodType,
    onPeriodSelected: (PnlPeriodType) -> Unit,
) {
    val periods =
        listOf(
            PnlPeriodType.DAY to stringResource(Res.string.pnl_period_day),
            PnlPeriodType.WEEK to stringResource(Res.string.pnl_period_week),
            PnlPeriodType.MONTH to stringResource(Res.string.pnl_period_month),
            PnlPeriodType.YEAR to stringResource(Res.string.pnl_period_year),
        )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        periods.forEach { (period, label) ->
            val isSelected = period == selectedPeriod
            val shape = RoundedCornerShape(50)
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(shape)
                        .background(if (isSelected) GoldDim else Surface)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) Gold.copy(alpha = 0.46f) else Border,
                            shape = shape,
                        )
                        .clickable { onPeriodSelected(period) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) Gold else TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PnlPeriodLabel(label: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
        )
    }
}

@Composable
private fun PnlPeriodNavigation(
    periodLabel: String,
    showPrevious: Boolean,
    showNext: Boolean,
    onNavigate: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PeriodNavButton(
            icon = painterResource(DsRes.drawable.ic_chevron_left),
            contentDescription = stringResource(Res.string.pnl_previous_period),
            enabled = showPrevious,
            onClick = { onNavigate(-1) },
        )
        Text(
            text = periodLabel,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        PeriodNavButton(
            icon = painterResource(DsRes.drawable.ic_chevron_right),
            contentDescription = stringResource(Res.string.pnl_next_period),
            enabled = showNext,
            onClick = { onNavigate(1) },
        )
    }
}

@Composable
private fun PeriodNavButton(
    icon: Painter,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier =
            Modifier
                .size(28.dp)
                .clip(shape)
                .background(if (enabled) Surface else Color.Transparent)
                .border(
                    width = 1.dp,
                    color = if (enabled) Border else Border.copy(alpha = 0.22f),
                    shape = shape,
                )
                .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(13.dp),
            tint = if (enabled) TextSecondary else TextMuted.copy(alpha = 0.35f),
        )
    }
}

@Composable
private fun WeekdayHeader() {
    val weekdays =
        listOf(
            stringResource(Res.string.weekday_sun),
            stringResource(Res.string.weekday_mon),
            stringResource(Res.string.weekday_tue),
            stringResource(Res.string.weekday_wed),
            stringResource(Res.string.weekday_thu),
            stringResource(Res.string.weekday_fri),
            stringResource(Res.string.weekday_sat),
        )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        weekdays.forEachIndexed { index, day ->
            val isWeekend = index == 0 || index == 6
            Text(
                text = day,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (isWeekend) TextMuted.copy(alpha = 0.55f) else TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(columnWeight(index, 7)),
            )
        }
    }
}

@Composable
private fun PnlGrid(
    cells: List<PnlCell>,
    columns: Int,
    periodType: PnlPeriodType,
    expanded: Boolean,
    firstYear: Int,
    firstMonth: Int,
    onCellClick: (year: Int, month: Int, day: Int, weekStartDay: Int, weekEndDay: Int) -> Unit,
) {
    val rows = cells.chunked(columns)
    val detailsLabel = stringResource(Res.string.pnl_details)

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                row.forEachIndexed { index, cell ->
                    if (cell.isPadding) {
                        Spacer(modifier = Modifier.weight(columnWeight(index, columns)))
                    } else {
                        PnlCellItem(
                            cell = cell,
                            periodType = periodType,
                            columns = columns,
                            expanded = expanded,
                            firstYear = firstYear,
                            firstMonth = firstMonth,
                            detailsLabel = detailsLabel,
                            modifier = Modifier.weight(columnWeight(index, columns)),
                            onClick = {
                                onCellClick(cell.year, cell.month, cell.day, cell.weekStartDay, cell.weekEndDay)
                            },
                        )
                    }
                }
                repeat(columns - row.size) { index ->
                    Spacer(modifier = Modifier.weight(columnWeight(row.size + index, columns)))
                }
            }
        }
    }
}

@Composable
private fun PnlCellItem(
    cell: PnlCell,
    periodType: PnlPeriodType,
    columns: Int,
    expanded: Boolean,
    firstYear: Int,
    firstMonth: Int,
    detailsLabel: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val label = cellLabel(cell, periodType, firstYear, firstMonth)
    val isWeekend = periodType == PnlPeriodType.DAY && (cell.dayOfWeek == 0 || cell.dayOfWeek == 6)
    val isFutureWeekend = isWeekend && cell.isFuture
    val isPastWeekend = isWeekend && !cell.isFuture
    val isDisabled = cell.isFuture || cell.isBeforeTransaction || isWeekend
    val value = cell.value
    val shape = RoundedCornerShape(8.dp)

    val height =
        when {
            columns == 7 && !expanded -> 36.dp
            columns == 7 -> 44.dp
            columns > 3 -> 44.dp
            else -> 38.dp
        }
    val dayFont: TextUnit =
        when {
            columns == 7 && !expanded -> 8.5.sp
            columns == 7 -> 9.5.sp
            columns > 3 -> 10.sp
            else -> 9.5.sp
        }
    val valueFont: TextUnit =
        when {
            columns == 7 && !expanded -> 8.sp
            columns == 7 -> 10.5.sp
            columns > 3 -> 11.sp
            else -> 10.5.sp
        }

    val numericValue = value ?: 0.0
    val backgroundColor =
        when {
            isFutureWeekend -> Color.Transparent
            isPastWeekend -> Color.Transparent
            numericValue == 0.0 -> Surface
            numericValue > 0 -> gainDimColor
            else -> lossDimColor
        }
    val valueColor =
        if (numericValue == 0.0) {
            TextMuted
        } else if (numericValue > 0) {
            gainColor
        } else {
            lossColor
        }

    Column(
        modifier =
            modifier
                .height(height)
                .clip(shape)
                .background(backgroundColor)
                .then(
                    if (isPastWeekend) {
                        Modifier.drawBehind {
                            val step = 6.dp.toPx()
                            val stroke = 1.dp.toPx()
                            var x = -size.height
                            while (x < size.width) {
                                drawLine(
                                    color = Border.copy(alpha = 0.55f),
                                    start = Offset(x, size.height),
                                    end = Offset(x + size.height, 0f),
                                    strokeWidth = stroke,
                                )
                                x += step
                            }
                        }
                    } else {
                        Modifier
                    },
                ).then(
                    if (cell.isCurrent) {
                        Modifier.border(1.5.dp, Gold, shape)
                    } else {
                        Modifier
                    },
                ).clickable(
                    enabled = !isDisabled,
                    onClickLabel = detailsLabel,
                    onClick = onClick,
                ).padding(horizontal = 2.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AutoSizeText(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            maxFontSize = dayFont,
            minFontSize = 6.sp,
            color = if (isDisabled) TextMuted.copy(alpha = 0.55f) else TextMuted,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
        when {
            isWeekend -> {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = stringResource(Res.string.pnl_weekend_marker),
                    fontSize = 9.sp,
                    color = TextMuted.copy(alpha = if (isFutureWeekend) 0.45f else 0.65f),
                )
            }

            !cell.isFuture && !cell.isBeforeTransaction -> {
                Spacer(modifier = Modifier.height(1.dp))
                val valueText =
                    if (value == null) {
                        stringResource(Res.string.pnl_no_data_marker)
                    } else if (value == 0.0) {
                        0.0.formatLocalized(2)
                    } else {
                        value.formatSigned(decimals = 2)
                    }
                AutoSizeText(
                    text = valueText,
                    modifier = Modifier.fillMaxWidth(),
                    maxFontSize = valueFont,
                    minFontSize = 6.sp,
                    color = valueColor,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun cellLabel(cell: PnlCell, periodType: PnlPeriodType, firstYear: Int, firstMonth: Int): String =
    when (periodType) {
        PnlPeriodType.DAY -> {
            stringResource(Res.string.pnl_day_label, cell.day)
        }

        PnlPeriodType.WEEK -> {
            stringResource(Res.string.pnl_week_cell_label, cell.week, cell.weekStartDay, cell.weekEndDay)
        }

        PnlPeriodType.MONTH -> {
            stringResource(Res.string.pnl_month_label, cell.month)
        }

        PnlPeriodType.YEAR -> {
            if (cell.year == firstYear) {
                stringResource(Res.string.pnl_year_cell_first_label, cell.year, firstMonth.pad2())
            } else {
                stringResource(Res.string.pnl_year_cell_label, cell.year)
            }
        }
    }

@Composable
private fun periodNavLabel(period: PnlPeriod?, type: PnlPeriodType): String {
    if (period == null) return ""
    return when (type) {
        PnlPeriodType.WEEK, PnlPeriodType.DAY -> {
            stringResource(Res.string.pnl_year_month_label, period.year, period.month)
        }

        PnlPeriodType.MONTH -> {
            stringResource(Res.string.pnl_year_label, period.year)
        }

        PnlPeriodType.YEAR -> {
            ""
        }
    }
}

private fun columnWeight(index: Int, columns: Int): Float =
    if (columns == 7 && (index == 0 || index == 6)) 0.55f else 1.1f
