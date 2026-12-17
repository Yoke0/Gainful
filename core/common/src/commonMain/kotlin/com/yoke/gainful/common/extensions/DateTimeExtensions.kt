package com.yoke.gainful.common.extensions

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

fun Instant.toLocalDate(timeZone: TimeZone): LocalDate = toLocalDateTime(timeZone).date

fun Long.toLocalDate(timeZone: TimeZone): LocalDate =
    Instant.fromEpochMilliseconds(this).toLocalDate(timeZone)

fun LocalDate.toEpochMillisAtStartOfDay(timeZone: TimeZone): Long =
    atStartOfDayIn(timeZone).toEpochMilliseconds()

fun Instant.millisUntilNextLocalMidnight(timeZone: TimeZone): Long {
    val nextDate = toLocalDateTime(timeZone).date.plus(1, DateTimeUnit.DAY)
    val nextMidnight = nextDate.atStartOfDayIn(timeZone)
    return (nextMidnight - this).inWholeMilliseconds.coerceAtLeast(1L)
}
