package com.yoke.gainful.feature.dashboard.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.common.extensions.pad2
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.feature.dashboard.DashboardIntent
import com.yoke.gainful.feature.dashboard.DashboardUiState
import com.yoke.gainful.feature.dashboard.PnlPeriodRequest
import com.yoke.gainful.feature.dashboard.matches
import com.yoke.gainful.feature.dashboard.nextPnlRequest
import com.yoke.gainful.feature.dashboard.previousPnlRequest
import com.yoke.gainful.model.PnlCell
import com.yoke.gainful.model.PnlData
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.ui.AutoSizeText
import com.yoke.gainful.ui.LocalTimeZone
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
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import gainful.core.designsystem.generated.resources.Res as DsRes

private const val PNL_LOADING_ALPHA = 0.55f
private const val PNL_SIZE_ANIMATION_MILLIS = 300

@Composable
internal fun PnlOverviewCard(
    uiState: DashboardUiState,
    expanded: Boolean,
    onIntent: (DashboardIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedPeriod = uiState.selectedPnlPeriod
    val today = Clock.System.now().toLocalDateTime(LocalTimeZone.current).date
    val periodBounds = uiState.pnlNavigationState(today)
    val selection = PnlPeriodRequest(selectedPeriod, uiState.pnlYear, uiState.pnlMonth)
    val previousData = uiState.previousPnlData?.takeIf { uiState.previousPnlRequest(today)?.matches(it.period) == true }
    val nextData = uiState.nextPnlData?.takeIf { uiState.nextPnlRequest(today)?.matches(it.period) == true }
    // Swipes require the exact preloaded neighbour. Arrow availability depends only on real
    // period boundaries so loading does not toggle their disabled style.
    val navigation =
        PnlNavigationState(
            canPrevious = periodBounds.canPrevious && previousData != null,
            canNext = periodBounds.canNext && nextData != null,
        )
    val contentAlpha =
        animateFloatAsState(
            targetValue = if (uiState.isPnlLoading) PNL_LOADING_ALPHA else 1f,
            animationSpec = tween(durationMillis = 160),
            label = "pnlLoadingAlpha",
        )
    // Keep the callbacks stable so the fixed period header and pager can skip unrelated
    // recompositions (loading, quote refreshes, drag frames) instead of rebuilding their children.
    val currentOnIntent = rememberUpdatedState(onIntent)
    val selectPeriod: (PnlPeriodType) -> Unit =
        remember {
            { periodType -> currentOnIntent.value(DashboardIntent.SelectPnlPeriod(periodType)) }
        }
    val navigatePeriod: (Int) -> Unit =
        remember {
            { direction -> currentOnIntent.value(DashboardIntent.NavigatePnlPeriod(direction)) }
        }
    val selectCell: (PnlCell, PnlPeriodType) -> Unit =
        remember {
            { cell, periodType ->
                currentOnIntent.value(
                    DashboardIntent.SelectPnlCell(
                        year = cell.year,
                        month = cell.month,
                        day = cell.day,
                        periodType = periodType,
                        weekStartDay = cell.weekStartDay,
                        weekEndDay = cell.weekEndDay,
                    ),
                )
            }
        }

    DashboardCard(modifier = modifier) {
        DashboardCardHeader(title = stringResource(Res.string.pnl_overview))

        PnlPeriodTabs(
            selectedPeriod = selectedPeriod,
            onPeriodSelected = selectPeriod,
        )

        Spacer(modifier = Modifier.height(12.dp))

        PnlPeriodNavigation(
            periodLabel =
                if (selectedPeriod == PnlPeriodType.YEAR) {
                    stringResource(
                        Res.string.pnl_total_period_label,
                        uiState.firstTransactionYear,
                        uiState.firstTransactionMonth.pad2(),
                    )
                } else {
                    periodNavLabel(selectedPeriod, uiState.pnlYear, uiState.pnlMonth)
                },
            previousEnabled = periodBounds.canPrevious,
            nextEnabled = periodBounds.canNext,
            onNavigate = navigatePeriod,
        )

        Spacer(modifier = Modifier.height(12.dp))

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
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            AnimatedContent(
                targetState = uiState.pnlData,
                contentKey = { it?.period?.type },
                transitionSpec = { pnlTypeContentTransform() },
                contentAlignment = Alignment.TopCenter,
                label = "pnlContent",
            ) { data ->
                if (data == null) {
                    PnlLoadingPlaceholder(loading = uiState.isPnlLoading)
                } else {
                    val matchesSelectedPeriod = selection.matches(data.period)
                    PnlPager(
                        current = data,
                        selection = selection,
                        previous = if (matchesSelectedPeriod) previousData else null,
                        next = if (matchesSelectedPeriod) nextData else null,
                        navigation = if (matchesSelectedPeriod) navigation else PnlNavigationState(false, false),
                        expanded = expanded,
                        firstYear = uiState.firstTransactionYear,
                        firstMonth = uiState.firstTransactionMonth,
                        cellsEnabled = matchesSelectedPeriod && !uiState.isPnlLoading,
                        onCellClick = selectCell,
                        onNavigate = navigatePeriod,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = contentAlpha.value
                                },
                    )
                }
            }
        }
    }
}

private fun AnimatedContentTransitionScope<PnlData?>.pnlTypeContentTransform(): ContentTransform {
    val sizeTransform =
        SizeTransform(clip = true) { _, _ ->
            tween(durationMillis = PNL_SIZE_ANIMATION_MILLIS, easing = FastOutSlowInEasing)
        }
    val initialType = initialState?.period?.type
    val targetType = targetState?.period?.type

    return if (initialType == null || targetType == null) {
        (fadeIn(tween(220)) togetherWith fadeOut(tween(140))) using sizeTransform
    } else {
        val forward = targetType.ordinal > initialType.ordinal
        (
            fadeIn(tween(220)) +
                slideInVertically(tween(240)) { height -> if (forward) height / 24 else -height / 24 }
        ) togetherWith (
            fadeOut(tween(140)) +
                slideOutVertically(tween(200)) { height -> if (forward) -height / 24 else height / 24 }
        ) using sizeTransform
    }
}

@Composable
private fun PnlLoadingPlaceholder(loading: Boolean) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(120.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            LoadingDots()
        }
    }
}

@Composable
internal fun PnlPeriodContent(
    data: PnlData,
    expanded: Boolean,
    firstYear: Int,
    firstMonth: Int,
    cellsEnabled: Boolean,
    onCellClick: (PnlCell, PnlPeriodType) -> Unit,
) {
    val periodType = data.period.type
    val columns = pnlGridColumns(periodType, expanded)
    // Day/Week months can need fewer than six rows. Reserving the six-row height keeps pager pages
    // equally tall; shorter months distribute the extra space between rows in PnlGrid.
    val fixedHeight =
        when (periodType) {
            PnlPeriodType.DAY -> pnlDayGridHeight(expanded)
            PnlPeriodType.WEEK -> pnlWeekGridHeight(expanded)
            else -> null
        }

    Column {
        if (periodType == PnlPeriodType.DAY) {
            WeekdayHeader()
            Spacer(modifier = Modifier.height(6.dp))
        }

        PnlGrid(
            cells = data.cells,
            columns = columns,
            periodType = periodType,
            expanded = expanded,
            firstYear = firstYear,
            firstMonth = firstMonth,
            cellsEnabled = cellsEnabled,
            fixedHeight = fixedHeight,
            onCellClick = onCellClick,
        )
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        periods.forEach { (period, label) ->
            val isSelected = period == selectedPeriod
            val shape = CircleShape
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(shape)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                        )
                        .border(
                            width = 1.dp,
                            color =
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            shape = shape,
                        )
                        .gainfulClickable(shape = shape) { onPeriodSelected(period) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

private val PnlPeriodLabelWidth = 112.dp
private val PnlPeriodNavSlotWidth = 38.dp
private val PnlPeriodNavGap = 6.dp

/**
 * Period navigation with fixed slots around a fixed-width label.
 *
 * Both arrows are always rendered in their reserved slots so the label centre and the arrow
 * positions never move. Unavailable directions use the disabled style instead of disappearing.
 */
@Composable
private fun PnlPeriodNavigation(
    periodLabel: String,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    onNavigate: (Int) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(32.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .width(PnlPeriodNavSlotWidth)
                    .padding(end = PnlPeriodNavGap),
            contentAlignment = Alignment.CenterEnd,
        ) {
            PeriodNavButton(
                icon = painterResource(DsRes.drawable.ic_chevron_left),
                contentDescription = stringResource(Res.string.pnl_previous_period),
                enabled = previousEnabled,
                onClick = { onNavigate(-1) },
            )
        }
        Box(
            modifier = Modifier.width(PnlPeriodLabelWidth),
            contentAlignment = Alignment.Center,
        ) {
            PnlPeriodLabelText(periodLabel)
        }
        Box(
            modifier =
                Modifier
                    .width(PnlPeriodNavSlotWidth)
                    .padding(start = PnlPeriodNavGap),
            contentAlignment = Alignment.CenterStart,
        ) {
            PeriodNavButton(
                icon = painterResource(DsRes.drawable.ic_chevron_right),
                contentDescription = stringResource(Res.string.pnl_next_period),
                enabled = nextEnabled,
                onClick = { onNavigate(1) },
            )
        }
    }
}

@Composable
private fun PnlPeriodLabelText(label: String) {
    Text(
        text = label,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun PeriodNavButton(
    icon: Painter,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = CircleShape
    GainfulPlainTooltip(text = contentDescription) {
        Box(
            modifier =
                Modifier
                    .size(32.dp)
                    .clip(shape)
                    .background(
                        if (enabled) {
                            MaterialTheme.colorScheme.surfaceContainer
                        } else {
                            Color.Transparent
                        },
                    )
                    .border(
                        width = 1.dp,
                        color =
                            if (enabled) {
                                MaterialTheme.colorScheme.outlineVariant
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                            },
                        shape = shape,
                    )
                    .gainfulClickable(shape = shape, enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(14.dp),
                tint =
                    if (enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    },
            )
        }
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
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        weekdays.forEachIndexed { index, day ->
            val isWeekend = index == 0 || index == 6
            Text(
                text = day,
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (isWeekend) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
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
    cellsEnabled: Boolean,
    fixedHeight: Dp?,
    onCellClick: (PnlCell, PnlPeriodType) -> Unit,
) {
    val rows = cells.chunked(columns)
    val detailsLabel = stringResource(Res.string.pnl_details)

    Column(
        modifier = if (fixedHeight != null) Modifier.height(fixedHeight) else Modifier,
        verticalArrangement =
            if (fixedHeight != null) {
                Arrangement.SpaceBetween
            } else {
                Arrangement.spacedBy(PnlGridRowGap)
            },
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                            enabled = cellsEnabled,
                            modifier = Modifier.weight(columnWeight(index, columns)),
                            onClick = { onCellClick(cell, periodType) },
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
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val label = cellLabel(cell, periodType, firstYear, firstMonth)
    val isWeekend = periodType == PnlPeriodType.DAY && (cell.dayOfWeek == 0 || cell.dayOfWeek == 6)
    val isFutureWeekend = isWeekend && cell.isFuture
    val isPastWeekend = isWeekend && !cell.isFuture
    val isDisabled = cell.isFuture || cell.isBeforeTransaction || isWeekend
    val value = cell.value
    val shape = MaterialTheme.shapes.small
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant

    val height = pnlCellHeight(columns, expanded)
    val dayFont: TextUnit =
        when {
            columns == 7 && !expanded -> 9.5.sp
            columns == 7 -> 10.5.sp
            columns > 3 -> 10.5.sp
            else -> 10.sp
        }
    val valueFont: TextUnit =
        when {
            columns == 7 && !expanded -> 8.5.sp
            columns == 7 -> 11.sp
            columns > 3 -> 11.5.sp
            else -> 11.sp
        }

    val numericValue = value ?: 0.0
    val backgroundColor =
        when {
            isFutureWeekend -> Color.Transparent
            isPastWeekend -> Color.Transparent
            numericValue == 0.0 -> MaterialTheme.colorScheme.surfaceContainer
            numericValue > 0 -> gainDimColor
            else -> lossDimColor
        }
    val valueColor =
        if (numericValue == 0.0) {
            MaterialTheme.colorScheme.onSurfaceVariant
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
                                    color = outlineVariant.copy(alpha = 0.55f),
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
                        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
                    } else {
                        Modifier
                    },
                ).gainfulClickable(
                    shape = shape,
                    enabled = enabled && !isDisabled,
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
            color =
                if (isDisabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
        )
        when {
            isWeekend -> {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = stringResource(Res.string.pnl_weekend_marker),
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (isFutureWeekend) 0.45f else 0.65f,
                        ),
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
                    minFontSize = 5.sp,
                    color = valueColor,
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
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
private fun periodNavLabel(periodType: PnlPeriodType, year: Int, month: Int): String =
    when (periodType) {
        PnlPeriodType.DAY, PnlPeriodType.WEEK -> {
            stringResource(Res.string.pnl_year_month_label, year, month)
        }

        PnlPeriodType.MONTH -> {
            stringResource(Res.string.pnl_year_label, year)
        }

        PnlPeriodType.YEAR -> {
            ""
        }
    }

private fun columnWeight(index: Int, columns: Int): Float =
    if (columns == 7 && (index == 0 || index == 6)) 0.55f else 1.1f
