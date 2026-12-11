package com.yoke.gainful.feature.dashboard

import com.yoke.gainful.model.PnlPeriod
import com.yoke.gainful.model.PnlPeriodType
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** The period that a previous/next navigation would show. */
internal data class PnlPeriodRequest(
    val type: PnlPeriodType,
    val year: Int,
    val month: Int,
)

/** Month is not part of an annual Month grid, and the Year grid always covers all history. */
internal fun PnlPeriodRequest.matches(period: PnlPeriod): Boolean =
    type == period.type &&
        (type == PnlPeriodType.YEAR || year == period.year) &&
        ((type != PnlPeriodType.DAY && type != PnlPeriodType.WEEK) || month == period.month)

internal fun DashboardUiState.previousPnlRequest(today: LocalDate): PnlPeriodRequest? =
    adjacentPnlRequest(direction = -1, today = today)

internal fun DashboardUiState.nextPnlRequest(today: LocalDate): PnlPeriodRequest? =
    adjacentPnlRequest(direction = 1, today = today)

private fun DashboardUiState.adjacentPnlRequest(direction: Int, today: LocalDate): PnlPeriodRequest? {
    if (direction != -1 && direction != 1) return null
    val firstMonth = LocalDate(firstTransactionYear, firstTransactionMonth, 1)
    val currentMonth = LocalDate(today.year, today.month.ordinal + 1, 1)
    return when (selectedPnlPeriod) {
        PnlPeriodType.DAY, PnlPeriodType.WEEK -> {
            val newDate = LocalDate(pnlYear, pnlMonth, 1).plus(direction, DateTimeUnit.MONTH)
            if (newDate !in firstMonth..currentMonth) return null
            PnlPeriodRequest(selectedPnlPeriod, newDate.year, newDate.month.ordinal + 1)
        }

        PnlPeriodType.MONTH -> {
            val newYear = pnlYear + direction
            if (newYear !in firstTransactionYear..today.year) return null
            PnlPeriodRequest(PnlPeriodType.MONTH, newYear, 1)
        }

        PnlPeriodType.YEAR -> {
            null
        }
    }
}
