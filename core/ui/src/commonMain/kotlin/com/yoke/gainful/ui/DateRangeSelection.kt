package com.yoke.gainful.ui

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.number

internal enum class DateRangeEndpoint {
    START,
    END,
}

internal data class DateRange(
    val start: LocalDate,
    val end: LocalDate,
) {
    val daysInclusive: Int
        get() = (end.toEpochDays() - start.toEpochDays() + 1).toInt()
}

internal enum class DateRangePreset {
    LAST_7_DAYS,
    LAST_30_DAYS,
    THIS_MONTH,
    LAST_MONTH,
    ;

    fun range(today: LocalDate): DateRange =
        when (this) {
            LAST_7_DAYS -> {
                DateRange(today.minus(6, DateTimeUnit.DAY), today)
            }

            LAST_30_DAYS -> {
                DateRange(today.minus(29, DateTimeUnit.DAY), today)
            }

            THIS_MONTH -> {
                DateRange(LocalDate(today.year, today.month.number, 1), today)
            }

            LAST_MONTH -> {
                val firstOfThisMonth = LocalDate(today.year, today.month.number, 1)
                val firstOfPreviousMonth = firstOfThisMonth.minus(1, DateTimeUnit.MONTH)
                DateRange(firstOfPreviousMonth, firstOfThisMonth.minus(1, DateTimeUnit.DAY))
            }
        }
}

/**
 * Resolves the preset that best describes [range]. Some presets overlap on the 7th and 30th of a
 * month; prefer "this month" in those cases so the quick row highlights the most specific choice.
 */
internal fun resolveDateRangePreset(
    range: DateRange,
    today: LocalDate,
): DateRangePreset? {
    if (DateRangePreset.THIS_MONTH.range(today) == range) return DateRangePreset.THIS_MONTH
    return DateRangePreset.entries.firstOrNull { it.range(today) == range }
}

internal data class DateRangeSelection(
    val start: LocalDate,
    val end: LocalDate,
    val activeEndpoint: DateRangeEndpoint,
) {
    val range: DateRange
        get() = DateRange(start, end)

    val daysInclusive: Int
        get() = range.daysInclusive
}

/**
 * Resolves an initial range for the picker. The picker always works with two endpoints, so a
 * missing endpoint is inferred from the one that is present; an empty range starts at the current
 * month and ends today.
 */
internal fun normalizeDateRange(
    initialStartDate: LocalDate?,
    initialEndDate: LocalDate?,
    today: LocalDate,
    selectableToTodayOnly: Boolean,
): DateRange {
    val monthStart = LocalDate(today.year, today.month.number, 1)
    val resolvedStart: LocalDate
    val resolvedEnd: LocalDate
    when {
        initialStartDate == null && initialEndDate == null -> {
            resolvedStart = monthStart
            resolvedEnd = today
        }

        initialStartDate == null -> {
            val end = initialEndDate!!
            resolvedStart = end
            resolvedEnd = end
        }

        initialEndDate == null -> {
            resolvedStart = initialStartDate
            resolvedEnd = if (initialStartDate <= today) today else initialStartDate
        }

        else -> {
            resolvedStart = initialStartDate
            resolvedEnd = initialEndDate
        }
    }

    var start = resolvedStart
    var end = resolvedEnd
    if (start > end) {
        val swap = start
        start = end
        end = swap
    }
    if (selectableToTodayOnly) {
        if (end > today) end = today
        if (start > end) start = end
    }
    return DateRange(start, end)
}

/**
 * Applies a tapped date to the active endpoint. The range always stays ordered: selecting an
 * endpoint outside the other side swaps the two anchors. Selecting a start date advances the
 * active anchor to the end date.
 */
internal fun selectDateInRange(
    selection: DateRangeSelection,
    date: LocalDate,
    today: LocalDate,
    selectableToTodayOnly: Boolean,
): DateRangeSelection {
    val safeDate = if (selectableToTodayOnly && date > today) today else date
    return when (selection.activeEndpoint) {
        DateRangeEndpoint.START -> {
            if (safeDate > selection.end) {
                DateRangeSelection(selection.end, safeDate, DateRangeEndpoint.END)
            } else {
                DateRangeSelection(safeDate, selection.end, DateRangeEndpoint.END)
            }
        }

        DateRangeEndpoint.END -> {
            if (safeDate < selection.start) {
                DateRangeSelection(safeDate, selection.start, DateRangeEndpoint.START)
            } else {
                DateRangeSelection(selection.start, safeDate, DateRangeEndpoint.END)
            }
        }
    }
}
