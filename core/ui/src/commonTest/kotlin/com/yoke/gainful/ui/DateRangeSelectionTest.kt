package com.yoke.gainful.ui

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class DateRangeSelectionTest {
    private val today = LocalDate(2025, 7, 10)

    @Test
    fun normalizeDateRangeDefaultsToTheCurrentMonth() {
        val range = normalizeDateRange(null, null, today, selectableToTodayOnly = true)

        assertEquals(LocalDate(2025, 7, 1), range.start)
        assertEquals(today, range.end)
        assertEquals(10, range.daysInclusive)
    }

    @Test
    fun normalizeDateRangeSwapsInvertedBounds() {
        val range =
            normalizeDateRange(
                initialStartDate = LocalDate(2025, 7, 8),
                initialEndDate = LocalDate(2025, 7, 2),
                today = today,
                selectableToTodayOnly = true,
            )

        assertEquals(LocalDate(2025, 7, 2), range.start)
        assertEquals(LocalDate(2025, 7, 8), range.end)
    }

    @Test
    fun normalizeDateRangeClampsFutureDates() {
        val range =
            normalizeDateRange(
                initialStartDate = LocalDate(2025, 7, 1),
                initialEndDate = LocalDate(2025, 7, 20),
                today = today,
                selectableToTodayOnly = true,
            )

        assertEquals(LocalDate(2025, 7, 1), range.start)
        assertEquals(today, range.end)
    }

    @Test
    fun normalizeDateRangeKeepsFutureDatesWhenAllowed() {
        val range =
            normalizeDateRange(
                initialStartDate = LocalDate(2025, 7, 1),
                initialEndDate = LocalDate(2025, 7, 20),
                today = today,
                selectableToTodayOnly = false,
            )

        assertEquals(LocalDate(2025, 7, 1), range.start)
        assertEquals(LocalDate(2025, 7, 20), range.end)
    }

    @Test
    fun normalizeDateRangeKeepsSingleSidedBounds() {
        val startOnly =
            normalizeDateRange(
                initialStartDate = LocalDate(2025, 7, 1),
                initialEndDate = null,
                today = today,
                selectableToTodayOnly = true,
            )
        val endOnly =
            normalizeDateRange(
                initialStartDate = null,
                initialEndDate = LocalDate(2025, 6, 15),
                today = today,
                selectableToTodayOnly = true,
            )

        assertEquals(LocalDate(2025, 7, 1), startOnly.start)
        assertEquals(today, startOnly.end)
        assertEquals(LocalDate(2025, 6, 15), endOnly.start)
        assertEquals(LocalDate(2025, 6, 15), endOnly.end)
    }

    @Test
    fun selectingStartDateAdvancesToTheEndEndpoint() {
        val selection =
            DateRangeSelection(
                start = LocalDate(2025, 6, 1),
                end = LocalDate(2025, 6, 30),
                activeEndpoint = DateRangeEndpoint.START,
            )

        val updated =
            selectDateInRange(
                selection = selection,
                date = LocalDate(2025, 6, 10),
                today = today,
                selectableToTodayOnly = true,
            )

        assertEquals(LocalDate(2025, 6, 10), updated.start)
        assertEquals(LocalDate(2025, 6, 30), updated.end)
        assertEquals(DateRangeEndpoint.END, updated.activeEndpoint)
    }

    @Test
    fun selectingStartDateAfterTheEndSwapsTheEndpoints() {
        val selection =
            DateRangeSelection(
                start = LocalDate(2025, 6, 1),
                end = LocalDate(2025, 6, 30),
                activeEndpoint = DateRangeEndpoint.START,
            )

        val updated =
            selectDateInRange(
                selection = selection,
                date = LocalDate(2025, 7, 5),
                today = today,
                selectableToTodayOnly = true,
            )

        assertEquals(LocalDate(2025, 6, 30), updated.start)
        assertEquals(LocalDate(2025, 7, 5), updated.end)
        assertEquals(DateRangeEndpoint.END, updated.activeEndpoint)
    }

    @Test
    fun selectingEndDateKeepsTheEndEndpoint() {
        val selection =
            DateRangeSelection(
                start = LocalDate(2025, 6, 1),
                end = LocalDate(2025, 6, 30),
                activeEndpoint = DateRangeEndpoint.END,
            )

        val updated =
            selectDateInRange(
                selection = selection,
                date = LocalDate(2025, 6, 20),
                today = today,
                selectableToTodayOnly = true,
            )

        assertEquals(LocalDate(2025, 6, 1), updated.start)
        assertEquals(LocalDate(2025, 6, 20), updated.end)
        assertEquals(DateRangeEndpoint.END, updated.activeEndpoint)
    }

    @Test
    fun selectingEndDateBeforeTheStartSwapsTheEndpoints() {
        val selection =
            DateRangeSelection(
                start = LocalDate(2025, 6, 1),
                end = LocalDate(2025, 6, 30),
                activeEndpoint = DateRangeEndpoint.END,
            )

        val updated =
            selectDateInRange(
                selection = selection,
                date = LocalDate(2025, 5, 20),
                today = today,
                selectableToTodayOnly = true,
            )

        assertEquals(LocalDate(2025, 5, 20), updated.start)
        assertEquals(LocalDate(2025, 6, 1), updated.end)
        assertEquals(DateRangeEndpoint.START, updated.activeEndpoint)
    }

    @Test
    fun selectingTheOppositeEndpointCreatesASingleDayRange() {
        val selection =
            DateRangeSelection(
                start = LocalDate(2025, 6, 1),
                end = LocalDate(2025, 6, 30),
                activeEndpoint = DateRangeEndpoint.START,
            )

        val updated =
            selectDateInRange(
                selection = selection,
                date = LocalDate(2025, 6, 30),
                today = today,
                selectableToTodayOnly = true,
            )

        assertEquals(LocalDate(2025, 6, 30), updated.start)
        assertEquals(LocalDate(2025, 6, 30), updated.end)
        assertEquals(DateRangeEndpoint.END, updated.activeEndpoint)
    }

    @Test
    fun presetsUseInclusiveBoundaries() {
        assertEquals(
            DateRange(LocalDate(2025, 7, 4), today),
            DateRangePreset.LAST_7_DAYS.range(today),
        )
        assertEquals(
            DateRange(LocalDate(2025, 6, 11), today),
            DateRangePreset.LAST_30_DAYS.range(today),
        )
        assertEquals(
            DateRange(LocalDate(2025, 7, 1), today),
            DateRangePreset.THIS_MONTH.range(today),
        )
        assertEquals(
            DateRange(LocalDate(2025, 6, 1), LocalDate(2025, 6, 30)),
            DateRangePreset.LAST_MONTH.range(today),
        )
        assertEquals(7, DateRangePreset.LAST_7_DAYS.range(today).daysInclusive)
        assertEquals(30, DateRangePreset.LAST_30_DAYS.range(today).daysInclusive)
    }

    @Test
    fun lastMonthCrossesTheYearBoundary() {
        val january = LocalDate(2025, 1, 15)

        val range = DateRangePreset.LAST_MONTH.range(january)

        assertEquals(LocalDate(2024, 12, 1), range.start)
        assertEquals(LocalDate(2024, 12, 31), range.end)
        assertEquals(31, range.daysInclusive)
    }

    @Test
    fun resolvePresetPrefersThisMonthWhenPresetsOverlap() {
        val seventh = LocalDate(2025, 7, 7)
        val seventhRange = DateRangePreset.THIS_MONTH.range(seventh)
        val thirtieth = LocalDate(2025, 7, 30)
        val thirtiethRange = DateRangePreset.THIS_MONTH.range(thirtieth)

        assertEquals(DateRangePreset.LAST_7_DAYS.range(seventh), seventhRange)
        assertEquals(DateRangePreset.THIS_MONTH, resolveDateRangePreset(seventhRange, seventh))
        assertEquals(DateRangePreset.LAST_30_DAYS.range(thirtieth), thirtiethRange)
        assertEquals(DateRangePreset.THIS_MONTH, resolveDateRangePreset(thirtiethRange, thirtieth))
    }

    @Test
    fun resolvePresetReturnsLastSevenDaysOutsideTheOverlap() {
        val eighth = LocalDate(2025, 7, 8)
        val range = DateRangePreset.LAST_7_DAYS.range(eighth)

        assertEquals(DateRangePreset.LAST_7_DAYS, resolveDateRangePreset(range, eighth))
    }
}
