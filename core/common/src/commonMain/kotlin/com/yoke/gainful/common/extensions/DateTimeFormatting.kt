package com.yoke.gainful.common.extensions

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

fun Int.pad2(): String = this.toString().padStart(2, '0')

fun Long.formatLocalizedDate(
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    return toLocalDate(timeZone).toString()
}

/** Short chart label, e.g. `07-10`. */
fun Long.formatLocalizedMonthDay(
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    val dateTime = Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone)
    return "${dateTime.month.number.pad2()}-${dateTime.day.pad2()}"
}

/** Local calendar year, e.g. `2026`. */
fun Long.localYear(
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): Int {
    return Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone).year
}

fun Long.formatLocalizedDateTime(
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    return Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone).toString().replace("T", " ")
}

fun Long.formatLocalizedTime(
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    val time = Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone)
    return "${time.hour.pad2()}:${time.minute.pad2()}"
}

/** Short list label, e.g. `07-10 10:15`. */
fun Long.formatLocalizedMonthDayTime(
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    val dateTime = Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone)
    return "${dateTime.month.number.pad2()}-${dateTime.day.pad2()} ${dateTime.hour.pad2()}:${dateTime.minute.pad2()}"
}

fun String.parseLocalizedDateTimeToEpochMillis(
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): Long {
    val dt = LocalDateTime.parse(this.replace(" ", "T"))
    return dt.toInstant(timeZone).toEpochMilliseconds()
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
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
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
        val millis = runCatching { LocalDateTime.parse(candidate).toInstant(timeZone).toEpochMilliseconds() }.getOrNull()
        if (millis != null) return millis
    }
    return null
}
