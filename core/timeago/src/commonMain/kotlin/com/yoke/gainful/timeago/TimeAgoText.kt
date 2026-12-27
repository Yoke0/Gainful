package com.yoke.gainful.timeago

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.yoke.gainful.ui.LocalTimeZone
import com.yoke.gainful.ui.formatDateText
import com.yoke.gainful.ui.formatMonthDayText
import gainful.core.timeago.generated.resources.Res
import gainful.core.timeago.generated.resources.time_ago_days_ago
import gainful.core.timeago.generated.resources.time_ago_hours_ago
import gainful.core.timeago.generated.resources.time_ago_just_now
import gainful.core.timeago.generated.resources.time_ago_minutes_ago
import gainful.core.timeago.generated.resources.time_ago_seconds_ago
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Returns the current time-ago label for [timestamp] and keeps it updated while
 * the composable is in composition.
 */
@Composable
fun rememberTimeAgoLabel(timestamp: Instant): TimeAgoLabel {
    val timeZone = LocalTimeZone.current
    val initialLabel =
        remember(timestamp, timeZone) {
            resolveTimeAgo(timestamp, Clock.System.now(), timeZone)
        }
    val label by produceState(
        initialValue = initialLabel,
        key1 = timestamp,
        key2 = timeZone,
    ) {
        while (true) {
            val now = Clock.System.now()
            val current = resolveTimeAgo(timestamp, now, timeZone)
            value = current

            val nextChange = nextTimeAgoChange(timestamp, now, timeZone)
            val wait =
                if (current is TimeAgoLabel.AbsoluteDate) {
                    nextChange
                } else {
                    minOf(nextChange, 60.seconds)
                }
            delay(wait.inWholeMilliseconds.coerceAtLeast(1).milliseconds)
        }
    }
    return label
}

/**
 * Formats a [TimeAgoLabel] with the current locale.
 */
@Composable
fun formatTimeAgoLabel(label: TimeAgoLabel): String =
    when (label) {
        TimeAgoLabel.JustNow -> {
            stringResource(Res.string.time_ago_just_now)
        }

        is TimeAgoLabel.SecondsAgo -> {
            pluralStringResource(
                Res.plurals.time_ago_seconds_ago,
                label.seconds,
                label.seconds,
            )
        }

        is TimeAgoLabel.MinutesAgo -> {
            pluralStringResource(
                Res.plurals.time_ago_minutes_ago,
                label.minutes,
                label.minutes,
            )
        }

        is TimeAgoLabel.HoursAgo -> {
            pluralStringResource(
                Res.plurals.time_ago_hours_ago,
                label.hours,
                label.hours,
            )
        }

        is TimeAgoLabel.DaysAgo -> {
            pluralStringResource(
                Res.plurals.time_ago_days_ago,
                label.days,
                label.days,
            )
        }

        is TimeAgoLabel.AbsoluteDate -> {
            if (label.includeYear) {
                label.date.formatDateText()
            } else {
                label.date.formatMonthDayText()
            }
        }
    }

/**
 * Returns the localized time-ago text for [timestamp] and keeps it updated while
 * the composable is in composition.
 */
@Composable
fun rememberTimeAgoText(timestamp: Instant): String =
    formatTimeAgoLabel(rememberTimeAgoLabel(timestamp))

/**
 * Convenience overload for epoch milliseconds, matching the app's timestamp fields.
 */
@Composable
fun rememberTimeAgoText(timestampMillis: Long): String =
    rememberTimeAgoText(Instant.fromEpochMilliseconds(timestampMillis))

@Preview(name = "Chinese", locale = "zh")
@Preview(name = "English", locale = "en")
@Composable
private fun TimeAgoTextPreview() {
    Column {
        listOf(
            TimeAgoLabel.JustNow,
            TimeAgoLabel.SecondsAgo(10),
            TimeAgoLabel.MinutesAgo(1),
            TimeAgoLabel.MinutesAgo(5),
            TimeAgoLabel.HoursAgo(1),
            TimeAgoLabel.DaysAgo(1),
            TimeAgoLabel.DaysAgo(3),
            TimeAgoLabel.AbsoluteDate(LocalDate(2026, 3, 15), includeYear = false),
            TimeAgoLabel.AbsoluteDate(LocalDate(2025, 3, 15), includeYear = true),
        ).forEach { label ->
            BasicText(text = formatTimeAgoLabel(label))
        }
    }
}
