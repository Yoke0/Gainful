package com.yoke.gainful.ui

import androidx.compose.runtime.Composable
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.date_format
import gainful.core.ui.generated.resources.day_before_yesterday
import gainful.core.ui.generated.resources.month_day_format
import gainful.core.ui.generated.resources.today
import gainful.core.ui.generated.resources.weekday_short_format
import gainful.core.ui.generated.resources.year_month_format
import gainful.core.ui.generated.resources.yesterday
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource

@Composable
fun LocalDate.formatDateText(): String =
    stringResource(Res.string.date_format, year, month.number, day)

@Composable
fun LocalDate.formatMonthDayText(): String =
    stringResource(Res.string.month_day_format, month.number, day)

@Composable
fun formatYearMonthText(year: Int, monthName: String): String =
    stringResource(Res.string.year_month_format, year, monthName)

@Composable
internal fun pickerDateMeta(
    date: LocalDate,
    today: LocalDate,
    weekdays: List<String>,
): String {
    val weekday = stringResource(Res.string.weekday_short_format, weekdays[date.dayOfWeek.ordinal])
    val relative =
        when (date) {
            today -> stringResource(Res.string.today)
            today.minus(1, DateTimeUnit.DAY) -> stringResource(Res.string.yesterday)
            today.minus(2, DateTimeUnit.DAY) -> stringResource(Res.string.day_before_yesterday)
            else -> null
        }
    return buildString {
        append(date.year)
        append(" · ")
        append(weekday)
        if (relative != null) {
            append(" · ")
            append(relative)
        }
    }
}
