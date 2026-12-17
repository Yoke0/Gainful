package com.yoke.gainful.common.extensions

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

fun Instant.toLocalDate(timeZone: TimeZone): LocalDate = toLocalDateTime(timeZone).date

fun Long.toLocalDate(timeZone: TimeZone): LocalDate =
    Instant.fromEpochMilliseconds(this).toLocalDate(timeZone)

fun LocalDate.toEpochMillisAtStartOfDay(timeZone: TimeZone): Long =
    atStartOfDayIn(timeZone).toEpochMilliseconds()
