package com.yoke.gainful.timeago

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Semantic labels for the Social-style relative time format.
 *
 * The Social style is based on elapsed time only. It does not use calendar-day
 * labels such as "today" or "yesterday".
 */
sealed interface TimeAgoLabel {
    data object JustNow : TimeAgoLabel

    data class SecondsAgo(val seconds: Int) : TimeAgoLabel

    data class MinutesAgo(val minutes: Int) : TimeAgoLabel

    data class HoursAgo(val hours: Int) : TimeAgoLabel

    data class DaysAgo(val days: Int) : TimeAgoLabel

    data class AbsoluteDate(
        val date: LocalDate,
        val includeYear: Boolean,
    ) : TimeAgoLabel
}

private val JUST_NOW_THRESHOLD = 10.seconds
private val SECONDS_THRESHOLD = 60.seconds
private val MINUTES_THRESHOLD = 60.minutes
private val HOURS_THRESHOLD = 24.hours
private val DAYS_THRESHOLD = 7.days

/**
 * Resolves the Social-style time-ago label for [timestamp] at [now].
 *
 * Future timestamps are clamped to [TimeAgoLabel.JustNow] to tolerate clock skew.
 * Intervals are half-open: a timestamp exactly 10 seconds old is "10 seconds ago",
 * exactly 60 seconds old is "1 minute ago", and exactly 7 days old switches to a date.
 *
 * @param timeZone Time zone used for the absolute date label.
 */
fun resolveTimeAgo(
    timestamp: Instant,
    now: Instant,
    timeZone: TimeZone,
): TimeAgoLabel {
    val elapsed = (now - timestamp).coerceAtLeast(Duration.ZERO)
    return when {
        elapsed < JUST_NOW_THRESHOLD -> {
            TimeAgoLabel.JustNow
        }

        elapsed < SECONDS_THRESHOLD -> {
            TimeAgoLabel.SecondsAgo(elapsed.inWholeSeconds.toInt())
        }

        elapsed < MINUTES_THRESHOLD -> {
            TimeAgoLabel.MinutesAgo(elapsed.inWholeMinutes.toInt())
        }

        elapsed < HOURS_THRESHOLD -> {
            TimeAgoLabel.HoursAgo(elapsed.inWholeHours.toInt())
        }

        elapsed < DAYS_THRESHOLD -> {
            TimeAgoLabel.DaysAgo(elapsed.inWholeDays.toInt())
        }

        else -> {
            val date = timestamp.toLocalDateTime(timeZone).date
            val nowDate = now.toLocalDateTime(timeZone).date
            TimeAgoLabel.AbsoluteDate(
                date = date,
                includeYear = date.year != nowDate.year,
            )
        }
    }
}

/**
 * Returns how long to wait before the label for [timestamp] may change.
 *
 * Relative labels are refreshed at the next unit boundary relative to [timestamp].
 * Absolute date labels are refreshed at the next local New Year so that the year
 * suffix can be added or removed when the local year changes.
 *
 * The returned duration is never negative.
 */
fun nextTimeAgoChange(
    timestamp: Instant,
    now: Instant,
    timeZone: TimeZone,
): Duration {
    val label = resolveTimeAgo(timestamp, now, timeZone)
    val next =
        when (label) {
            TimeAgoLabel.JustNow -> {
                timestamp + JUST_NOW_THRESHOLD
            }

            is TimeAgoLabel.SecondsAgo -> {
                timestamp + (label.seconds + 1).seconds
            }

            is TimeAgoLabel.MinutesAgo -> {
                timestamp + (label.minutes + 1).minutes
            }

            is TimeAgoLabel.HoursAgo -> {
                timestamp + (label.hours + 1).hours
            }

            is TimeAgoLabel.DaysAgo -> {
                timestamp + (label.days + 1).days
            }

            is TimeAgoLabel.AbsoluteDate -> {
                val nowDate = now.toLocalDateTime(timeZone).date
                LocalDate(nowDate.year + 1, 1, 1).atStartOfDayIn(timeZone)
            }
        }
    return (next - now).coerceAtLeast(Duration.ZERO)
}
