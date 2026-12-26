package com.yoke.gainful.feature.dashboard.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yoke.gainful.feature.dashboard.DashboardUiState
import com.yoke.gainful.feature.dashboard.PnlPeriodRequest
import com.yoke.gainful.feature.dashboard.matches
import com.yoke.gainful.feature.dashboard.nextPnlRequest
import com.yoke.gainful.feature.dashboard.previousPnlRequest
import com.yoke.gainful.model.PnlPeriod
import com.yoke.gainful.model.PnlPeriodType
import kotlinx.datetime.LocalDate

/** A suspended snap must not navigate a tab or pending period selected after the drag ended. */
internal fun pnlSwipeCanCommit(
    initialPeriod: PnlPeriod,
    currentPeriod: PnlPeriod,
    initialSelection: PnlPeriodRequest,
    currentSelection: PnlPeriodRequest,
): Boolean =
    initialPeriod == currentPeriod && initialSelection == currentSelection && currentSelection.matches(currentPeriod)

/** Keep a completed swipe on its neighbour until the corresponding data has been committed. */
internal fun pnlRenderedOffset(current: PnlPeriod, committed: PnlPeriod?, visualOffsetPx: Float): Float =
    if (current == committed) 0f else visualOffsetPx

/** Cell taps must not select a page that is moving or waiting for its navigation commit. */
internal fun pnlCellsInteractive(
    enabled: Boolean,
    matchesSelection: Boolean,
    dragging: Boolean,
    settling: Boolean,
    awaitingCommit: Boolean,
): Boolean = enabled && matchesSelection && !dragging && !settling && !awaitingCommit

/** Minimum horizontal drag distance before a swipe changes the P&L period. */
internal val PnlSwipeThreshold = 56.dp

/** Basic vertical gap between P&L grid rows. */
internal val PnlGridRowGap = 6.dp

/** A Gregorian month never needs more than six Sunday-first calendar rows. */
internal const val PNL_MAX_DAY_ROWS = 6

/** Week cells fit into at most two grid rows with the current 3/4-column layouts. */
internal const val PNL_MAX_WEEK_ROWS = 2

/** Fraction of the finger travel kept while dragging against a disabled period. */
internal const val PNL_BOUNDARY_DRAG_RESISTANCE = 0.35f

/** Grid column count; Week, Month, and Year share the same 3/4-column layout. */
internal fun pnlGridColumns(periodType: PnlPeriodType, expanded: Boolean): Int =
    when (periodType) {
        PnlPeriodType.DAY -> 7
        PnlPeriodType.WEEK, PnlPeriodType.MONTH, PnlPeriodType.YEAR -> if (expanded) 4 else 3
    }

/** Whether the P&L overview can move to the previous or next period. */
internal data class PnlNavigationState(
    val canPrevious: Boolean,
    val canNext: Boolean,
)

/** Row height used by a P&L cell; the Day grid reuses it to reserve a fixed height. */
internal fun pnlCellHeight(columns: Int, expanded: Boolean): Dp =
    when {
        columns == 7 && !expanded -> 36.dp
        columns == 7 -> 44.dp
        columns > 3 -> 44.dp
        else -> 38.dp
    }

/**
 * Fixed Day calendar height based on the maximum six rows, so 5-row months keep the card height
 * stable while their extra space is distributed between rows.
 */
internal fun pnlDayGridHeight(expanded: Boolean): Dp =
    pnlCellHeight(columns = 7, expanded = expanded) * PNL_MAX_DAY_ROWS +
        PnlGridRowGap * (PNL_MAX_DAY_ROWS - 1)

/**
 * Fixed Week calendar height based on the maximum two grid rows. Keeping Week pages equally tall
 * lets the pager show the previous/next week grid without changing the card height mid-drag.
 */
internal fun pnlWeekGridHeight(expanded: Boolean): Dp =
    pnlCellHeight(columns = if (expanded) 4 else 3, expanded = expanded) * PNL_MAX_WEEK_ROWS +
        PnlGridRowGap * (PNL_MAX_WEEK_ROWS - 1)

internal fun DashboardUiState.pnlNavigationState(today: LocalDate): PnlNavigationState =
    PnlNavigationState(
        canPrevious = previousPnlRequest(today) != null,
        canNext = nextPnlRequest(today) != null,
    )

/**
 * Horizontal offset applied while dragging. Travel is 1:1 in an available direction, damped when
 * the user pulls against a boundary, and clamped so the grid cannot be dragged out of the card.
 */
internal fun pnlDragOffset(
    rawDragPx: Float,
    navigation: PnlNavigationState,
    maxOffsetPx: Float,
): Float {
    val resisted =
        when {
            rawDragPx < 0f && !navigation.canNext -> rawDragPx * PNL_BOUNDARY_DRAG_RESISTANCE
            rawDragPx > 0f && !navigation.canPrevious -> rawDragPx * PNL_BOUNDARY_DRAG_RESISTANCE
            else -> rawDragPx
        }
    return resisted.coerceIn(-maxOffsetPx, maxOffsetPx)
}

/**
 * Horizontal slide direction between two periods of the same type.
 *
 * `1` means the target is newer (slide in from the right), `-1` means older, and `0` means the
 * periods are identical or use different granularities.
 */
internal fun pnlPeriodDirection(initial: PnlPeriod, target: PnlPeriod): Int {
    if (initial.type != target.type) return 0
    return (pnlPeriodOrder(target) - pnlPeriodOrder(initial)).coerceIn(-1, 1)
}

private fun pnlPeriodOrder(period: PnlPeriod): Int =
    when (period.type) {
        PnlPeriodType.DAY, PnlPeriodType.WEEK -> period.year * 12 + period.month
        PnlPeriodType.MONTH, PnlPeriodType.YEAR -> period.year
    }

/**
 * Resolves a completed horizontal drag into a period-navigation direction, or `null` when the
 * drag is below the threshold or blocked by a period boundary.
 */
internal fun resolvePnlSwipe(
    totalDragPx: Float,
    thresholdPx: Float,
    navigation: PnlNavigationState,
): Int? =
    when {
        totalDragPx <= -thresholdPx && navigation.canNext -> 1
        totalDragPx >= thresholdPx && navigation.canPrevious -> -1
        else -> null
    }
