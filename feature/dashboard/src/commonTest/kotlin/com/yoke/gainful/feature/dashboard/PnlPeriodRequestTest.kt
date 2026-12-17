package com.yoke.gainful.feature.dashboard

import com.yoke.gainful.common.time.TimeSnapshot
import com.yoke.gainful.model.PnlPeriod
import com.yoke.gainful.model.PnlPeriodType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PnlPeriodRequestTest {
    private val today = LocalDate(2026, 12, 10)

    @Test
    fun dayRequestsAreBoundedByFirstAndCurrentMonth() {
        val current = state(PnlPeriodType.DAY, 2026, 12)
        assertEquals(PnlPeriodRequest(PnlPeriodType.DAY, 2026, 11), current.previousPnlRequest(today))
        assertNull(current.nextPnlRequest(today))

        val first = state(PnlPeriodType.DAY, 2023, 8)
        assertNull(first.previousPnlRequest(today))
        assertEquals(PnlPeriodRequest(PnlPeriodType.DAY, 2023, 9), first.nextPnlRequest(today))

        val middle = state(PnlPeriodType.DAY, 2025, 1)
        assertEquals(PnlPeriodRequest(PnlPeriodType.DAY, 2024, 12), middle.previousPnlRequest(today))
        assertEquals(PnlPeriodRequest(PnlPeriodType.DAY, 2025, 2), middle.nextPnlRequest(today))
    }

    @Test
    fun weekRequestsUseTheSameMonthBounds() {
        val current = state(PnlPeriodType.WEEK, 2026, 12)
        assertEquals(PnlPeriodRequest(PnlPeriodType.WEEK, 2026, 11), current.previousPnlRequest(today))
        assertNull(current.nextPnlRequest(today))
    }

    @Test
    fun monthRequestsAreBoundedByFirstAndCurrentYear() {
        val current = state(PnlPeriodType.MONTH, 2026, 1)
        assertEquals(PnlPeriodRequest(PnlPeriodType.MONTH, 2025, 1), current.previousPnlRequest(today))
        assertNull(current.nextPnlRequest(today))

        val first = state(PnlPeriodType.MONTH, 2023, 1)
        assertNull(first.previousPnlRequest(today))
        assertEquals(PnlPeriodRequest(PnlPeriodType.MONTH, 2024, 1), first.nextPnlRequest(today))
    }

    @Test
    fun yearHasNoAdjacentPeriods() {
        val state = state(PnlPeriodType.YEAR, 2026, 1)
        assertNull(state.previousPnlRequest(today))
        assertNull(state.nextPnlRequest(today))
    }

    @Test
    fun cachedPeriodsMustMatchTheExactRequestedGranularity() {
        val day = PnlPeriodRequest(PnlPeriodType.DAY, 2026, 11)
        assertTrue(day.matches(PnlPeriod(PnlPeriodType.DAY, 2026, 11)))
        assertFalse(day.matches(PnlPeriod(PnlPeriodType.DAY, 2026, 12)))
        assertFalse(day.matches(PnlPeriod(PnlPeriodType.DAY, 2025, 11)))
        assertFalse(day.matches(PnlPeriod(PnlPeriodType.WEEK, 2026, 11)))

        val month = PnlPeriodRequest(PnlPeriodType.MONTH, 2026, 11)
        assertTrue(month.matches(PnlPeriod(PnlPeriodType.MONTH, 2026)))
        assertFalse(month.matches(PnlPeriod(PnlPeriodType.MONTH, 2025)))

        val year = PnlPeriodRequest(PnlPeriodType.YEAR, 2025, 11)
        assertTrue(year.matches(PnlPeriod(PnlPeriodType.YEAR, 2026)))
        assertFalse(year.matches(PnlPeriod(PnlPeriodType.MONTH, 2026)))
    }

    private fun state(type: PnlPeriodType, year: Int, month: Int) =
        DashboardUiState(
            time = TimeSnapshot(today = today, timeZone = TimeZone.UTC),
            selectedPnlPeriod = type,
            pnlYear = year,
            pnlMonth = month,
            firstTransactionYear = 2023,
            firstTransactionMonth = 8,
        )
}
