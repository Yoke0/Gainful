package com.yoke.gainful.common.extensions

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/*
 * Pure date/time formatting and parsing helpers shared by KMP modules.
 *
 * These helpers do not depend on Compose resources. The `formatLocalized*` names are kept for
 * compatibility; their output uses stable patterns such as `yyyy-MM-dd` and `HH:mm`. Localized
 * Compose display text lives in `core/ui`'s `DateTimeText` helpers.
 *
 * Functions taking a [TimeZone] default to the device's current time zone. Pass the observed zone
 * explicitly when the value should follow the UI's current time zone.
 */

/** Formats the number with at least two digits. */
fun Int.pad2(): String = this.toString().padStart(2, '0')

/** Formats an hour and minute as `HH:mm`. */
fun formatTimeText(hour: Int, minute: Int): String = "${hour.pad2()}:${minute.pad2()}"

// Local date and time formatting

/** Formats the date as `yyyy-MM-dd`. */
fun LocalDate.formatIsoDate(): String = toString()

/** Formats the date as `MM-dd`. */
fun LocalDate.formatIsoMonthDay(): String = "${month.number.pad2()}-${day.pad2()}"

/** Formats the date as `yyyyMMdd`. */
fun LocalDate.formatCompactDate(): String =
    "${year.toString().padStart(4, '0')}${month.number.pad2()}${day.pad2()}"

/** Formats the time as `HH:mm`. */
fun LocalTime.formatClockTime(): String = formatTimeText(hour, minute)

/** Formats the time as `HH:mm`. */
fun LocalDateTime.formatClockTime(): String = formatTimeText(hour, minute)

/** Formats the date and time separated by a space, e.g. `2026-12-05 09:30` or `2026-12-05 09:30:45`. */
fun LocalDateTime.formatIsoDateTime(): String = toString().replace("T", " ")

/** Formats the date and time as `yyyy-MM-dd HH:mm`. */
fun LocalDateTime.formatIsoDateTimeMinute(): String = "${date.formatIsoDate()} ${formatTimeText(hour, minute)}"

/** Formats the date and time as `yyyyMMddHHmm`. */
fun LocalDateTime.formatCompactDateTime(): String = "${date.formatCompactDate()}${hour.pad2()}${minute.pad2()}"

// Epoch-millis formatting

/** Formats epoch milliseconds as `yyyy-MM-dd` in [timeZone]. */
fun Long.formatLocalizedDate(
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): String {
    return Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone).date.formatIsoDate()
}

/** Formats epoch milliseconds as `MM-dd` in [timeZone]. */
fun Long.formatLocalizedMonthDay(
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): String {
    return Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone).date.formatIsoMonthDay()
}

/** Returns the local calendar year of epoch milliseconds in [timeZone], e.g. `2026`. */
fun Long.localYear(
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): Int {
    return Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone).year
}

/** Formats epoch milliseconds as `HH:mm` in [timeZone]. */
fun Long.formatLocalizedTime(
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): String {
    return Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone).formatClockTime()
}

/** Formats epoch milliseconds as local date-time text separated by a space in [timeZone]. */
fun Long.formatLocalizedDateTime(
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): String {
    return Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone).formatIsoDateTime()
}

/** Formats epoch milliseconds as `yyyy-MM-dd HH:mm` in [timeZone]. */
fun Long.formatLocalizedDateTimeMinute(
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): String {
    return Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone).formatIsoDateTimeMinute()
}

/** Formats epoch milliseconds as `MM-dd HH:mm` in [timeZone]. */
fun Long.formatLocalizedMonthDayTime(
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): String {
    val dateTime = Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone)
    return "${dateTime.date.formatIsoMonthDay()} ${formatTimeText(dateTime.hour, dateTime.minute)}"
}

// Parsing

/** Parses `yyyy-MM-dd HH:mm` or `yyyy-MM-dd HH:mm:ss` in [timeZone]. */
fun String.parseLocalizedDateTimeToEpochMillis(
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): Long {
    val dt = LocalDateTime.parse(this.replace(" ", "T"))
    return dt.toInstant(timeZone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
}

/**
 * Lenient local date-time parsing for CSV import.
 *
 * Accepts (space or `T` separated):
 * - `yyyy-MM-dd HH:mm` (minute precision, no seconds)
 * - `yyyy-MM-dd HH:mm:ss` (optionally with fractional seconds)
 * - `yyyy-MM-dd` (date only, treated as midnight)
 *
 * Returns `null` instead of throwing on malformed input.
 */
fun String.tryParseLocalizedDateTimeToEpochMillis(
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): Long? {
    val normalized = this.trim().replace(" ", "T")
    if (normalized.isBlank()) return null

    val candidates =
        buildList {
            add(normalized)
            if (':' in normalized && normalized.substringAfterLast('T').count { it == ':' } == 1) {
                // java.time requires seconds — pad "HH:mm" to "HH:mm:00"
                add("$normalized:00")
            } else if (':' !in normalized) {
                // date only — treat as midnight
                add("${normalized}T00:00:00")
            }
        }

    for (candidate in candidates) {
        val millis =
            runCatching {
                LocalDateTime.parse(candidate).toInstant(timeZone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
            }.getOrNull()
        if (millis != null) return millis
    }
    return null
}
