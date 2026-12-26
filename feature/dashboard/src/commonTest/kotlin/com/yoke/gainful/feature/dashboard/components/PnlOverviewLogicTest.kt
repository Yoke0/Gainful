package com.yoke.gainful.feature.dashboard.components

import androidx.compose.ui.unit.dp
import com.yoke.gainful.feature.dashboard.DashboardUiState
import com.yoke.gainful.feature.dashboard.PnlPeriodRequest
import com.yoke.gainful.model.PnlPeriod
import com.yoke.gainful.model.PnlPeriodType
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PnlOverviewLogicTest {
    private val today = LocalDate(2026, 12, 10)

    @Test
    fun dayNavigationIsBoundedByFirstAndCurrentMonth() {
        val first = state(PnlPeriodType.DAY, 2023, 8).pnlNavigationState(today)
        assertFalse(first.canPrevious)
        assertTrue(first.canNext)

        val middle = state(PnlPeriodType.DAY, 2025, 1).pnlNavigationState(today)
        assertTrue(middle.canPrevious)
        assertTrue(middle.canNext)

        val current = state(PnlPeriodType.DAY, 2026, 12).pnlNavigationState(today)
        assertTrue(current.canPrevious)
        assertFalse(current.canNext)
    }

    @Test
    fun weekNavigationUsesTheSameMonthBounds() {
        val first = state(PnlPeriodType.WEEK, 2023, 8).pnlNavigationState(today)
        assertFalse(first.canPrevious)
        assertTrue(first.canNext)

        val current = state(PnlPeriodType.WEEK, 2026, 12).pnlNavigationState(today)
        assertTrue(current.canPrevious)
        assertFalse(current.canNext)
    }

    @Test
    fun monthNavigationIsBoundedByFirstAndCurrentYear() {
        val first = state(PnlPeriodType.MONTH, 2023, 1).pnlNavigationState(today)
        assertFalse(first.canPrevious)
        assertTrue(first.canNext)

        val current = state(PnlPeriodType.MONTH, 2026, 1).pnlNavigationState(today)
        assertTrue(current.canPrevious)
        assertFalse(current.canNext)
    }

    @Test
    fun yearNavigationIsDisabled() {
        val navigation = state(PnlPeriodType.YEAR, 2026, 1).pnlNavigationState(today)
        assertFalse(navigation.canPrevious)
        assertFalse(navigation.canNext)
    }

    @Test
    fun periodDirectionFollowsChronologyWithinTheSameType() {
        assertEquals(1, pnlPeriodDirection(period(PnlPeriodType.DAY, 2026, 11), period(PnlPeriodType.DAY, 2026, 12)))
        assertEquals(-1, pnlPeriodDirection(period(PnlPeriodType.DAY, 2026, 12), period(PnlPeriodType.DAY, 2026, 11)))
        assertEquals(0, pnlPeriodDirection(period(PnlPeriodType.DAY, 2026, 12), period(PnlPeriodType.DAY, 2026, 12)))
        assertEquals(0, pnlPeriodDirection(period(PnlPeriodType.DAY, 2026, 12), period(PnlPeriodType.WEEK, 2026, 12)))
        assertEquals(1, pnlPeriodDirection(period(PnlPeriodType.MONTH, 2025, 1), period(PnlPeriodType.MONTH, 2026, 1)))
    }

    @Test
    fun swipeResolvesDirectionOnlyWhenMovementAndBoundaryAllowIt() {
        val navigation = PnlNavigationState(canPrevious = true, canNext = true)

        assertEquals(1, resolvePnlSwipe(totalDragPx = -80f, thresholdPx = 56f, navigation = navigation))
        assertEquals(-1, resolvePnlSwipe(totalDragPx = 80f, thresholdPx = 56f, navigation = navigation))
        assertNull(resolvePnlSwipe(totalDragPx = -40f, thresholdPx = 56f, navigation = navigation))
        assertNull(
            resolvePnlSwipe(
                totalDragPx = -80f,
                thresholdPx = 56f,
                navigation = PnlNavigationState(canPrevious = false, canNext = false),
            ),
        )
        assertNull(
            resolvePnlSwipe(
                totalDragPx = 80f,
                thresholdPx = 56f,
                navigation = PnlNavigationState(canPrevious = false, canNext = true),
            ),
        )
    }

    @Test
    fun weekMonthAndYearShareTheThreeOrFourColumnLayout() {
        assertEquals(7, pnlGridColumns(PnlPeriodType.DAY, expanded = false))
        assertEquals(7, pnlGridColumns(PnlPeriodType.DAY, expanded = true))
        listOf(PnlPeriodType.WEEK, PnlPeriodType.MONTH, PnlPeriodType.YEAR).forEach { periodType ->
            assertEquals(3, pnlGridColumns(periodType, expanded = false))
            assertEquals(4, pnlGridColumns(periodType, expanded = true))
        }
    }

    @Test
    fun dayGridReservesSixRowsForStableMonthHeight() {
        assertEquals(36.dp, pnlCellHeight(columns = 7, expanded = false))
        assertEquals(44.dp, pnlCellHeight(columns = 7, expanded = true))
        assertEquals(246.dp, pnlDayGridHeight(expanded = false))
        assertEquals(294.dp, pnlDayGridHeight(expanded = true))
        assertEquals(82.dp, pnlWeekGridHeight(expanded = false))
        assertEquals(94.dp, pnlWeekGridHeight(expanded = true))
    }

    @Test
    fun dragOffsetFollowsTheFingerAndDampsAtBoundaries() {
        val both = PnlNavigationState(canPrevious = true, canNext = true)
        assertEquals(80f, pnlDragOffset(rawDragPx = 80f, navigation = both, maxOffsetPx = 200f), 0.001f)
        assertEquals(-80f, pnlDragOffset(rawDragPx = -80f, navigation = both, maxOffsetPx = 200f), 0.001f)
        assertEquals(200f, pnlDragOffset(rawDragPx = 300f, navigation = both, maxOffsetPx = 200f), 0.001f)
        assertEquals(-200f, pnlDragOffset(rawDragPx = -300f, navigation = both, maxOffsetPx = 200f), 0.001f)

        val previousOnly = PnlNavigationState(canPrevious = true, canNext = false)
        assertEquals(80f, pnlDragOffset(rawDragPx = 80f, navigation = previousOnly, maxOffsetPx = 200f), 0.001f)
        assertEquals(-28f, pnlDragOffset(rawDragPx = -80f, navigation = previousOnly, maxOffsetPx = 200f), 0.001f)

        val none = PnlNavigationState(canPrevious = false, canNext = false)
        assertEquals(28f, pnlDragOffset(rawDragPx = 80f, navigation = none, maxOffsetPx = 200f), 0.001f)
        assertEquals(-28f, pnlDragOffset(rawDragPx = -80f, navigation = none, maxOffsetPx = 200f), 0.001f)
    }

    @Test
    fun suspendedSwipeCannotCommitAfterATabOrPendingPeriodChange() {
        val displayed = period(PnlPeriodType.DAY, 2026, 11)
        val selection = PnlPeriodRequest(PnlPeriodType.DAY, 2026, 11)

        assertTrue(pnlSwipeCanCommit(displayed, displayed, selection, selection))
        assertFalse(pnlSwipeCanCommit(displayed, displayed, selection, selection.copy(type = PnlPeriodType.MONTH)))
        assertFalse(pnlSwipeCanCommit(displayed, displayed, selection, selection.copy(month = 10)))
        assertFalse(pnlSwipeCanCommit(displayed, displayed.copy(month = 10), selection, selection))
    }

    @Test
    fun completedSwipeKeepsNeighbourVisibleUntilItsPeriodBecomesCurrent() {
        val oldPeriod = period(PnlPeriodType.DAY, 2026, 11)
        val committed = period(PnlPeriodType.DAY, 2026, 12)

        assertEquals(-320f, pnlRenderedOffset(oldPeriod, committed, -320f))
        assertEquals(0f, pnlRenderedOffset(committed, committed, -320f))
        assertEquals(80f, pnlRenderedOffset(oldPeriod, null, 80f))
    }

    @Test
    fun movingOrStalePagesCannotOpenCellDetails() {
        assertTrue(pnlCellsInteractive(true, true, false, false, false))
        assertFalse(pnlCellsInteractive(false, true, false, false, false))
        assertFalse(pnlCellsInteractive(true, false, false, false, false))
        assertFalse(pnlCellsInteractive(true, true, true, false, false))
        assertFalse(pnlCellsInteractive(true, true, false, true, false))
        assertFalse(pnlCellsInteractive(true, true, false, false, true))
    }

    private fun state(period: PnlPeriodType, year: Int, month: Int) =
        DashboardUiState(
            selectedPnlPeriod = period,
            pnlYear = year,
            pnlMonth = month,
            firstTransactionYear = 2023,
            firstTransactionMonth = 8,
        )

    private fun period(type: PnlPeriodType, year: Int, month: Int) =
        PnlPeriod(type = type, year = year, month = month)
}
