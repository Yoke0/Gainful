package com.yoke.gainful.timeago

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class TimeAgoTest {
    private val timeZone = TimeZoneContext.System.get("Asia/Shanghai")
    private val now = Instant.parse("2026-12-24T12:00:00Z")

    @Test
    fun justNowBeforeTenSeconds() {
        assertEquals(
            TimeAgoLabel.JustNow,
            resolveTimeAgo(now - 9.seconds - 999.milliseconds, now, timeZone),
        )
        assertEquals(
            TimeAgoLabel.JustNow,
            resolveTimeAgo(now, now, timeZone),
        )
    }

    @Test
    fun secondsFromTenSecondsUntilSixtySeconds() {
        assertEquals(
            TimeAgoLabel.SecondsAgo(10),
            resolveTimeAgo(now - 10.seconds, now, timeZone),
        )
        assertEquals(
            TimeAgoLabel.SecondsAgo(59),
            resolveTimeAgo(now - 59.seconds - 999.milliseconds, now, timeZone),
        )
    }

    @Test
    fun minutesFromSixtySecondsUntilSixtyMinutes() {
        assertEquals(
            TimeAgoLabel.MinutesAgo(1),
            resolveTimeAgo(now - 60.seconds, now, timeZone),
        )
        assertEquals(
            TimeAgoLabel.MinutesAgo(59),
            resolveTimeAgo(now - 59.minutes - 59.seconds, now, timeZone),
        )
    }

    @Test
    fun hoursFromSixtyMinutesUntilTwentyFourHours() {
        assertEquals(
            TimeAgoLabel.HoursAgo(1),
            resolveTimeAgo(now - 60.minutes, now, timeZone),
        )
        assertEquals(
            TimeAgoLabel.HoursAgo(23),
            resolveTimeAgo(now - 23.hours - 59.minutes, now, timeZone),
        )
    }

    @Test
    fun daysFromTwentyFourHoursUntilSevenDays() {
        assertEquals(
            TimeAgoLabel.DaysAgo(1),
            resolveTimeAgo(now - 24.hours, now, timeZone),
        )
        assertEquals(
            TimeAgoLabel.DaysAgo(6),
            resolveTimeAgo(now - 6.days - 23.hours, now, timeZone),
        )
        assertEquals(
            TimeAgoLabel.DaysAgo(6),
            resolveTimeAgo(now - 7.days + 1.milliseconds, now, timeZone),
        )
    }

    @Test
    fun absoluteDateAtSevenDays() {
        assertEquals(
            TimeAgoLabel.AbsoluteDate(
                date = LocalDate(2026, 12, 17),
                includeYear = false,
            ),
            resolveTimeAgo(now - 7.days, now, timeZone),
        )
    }

    @Test
    fun absoluteDateUsesLocalTimeZone() {
        val localNow = Instant.parse("2026-01-10T00:30:00Z")
        val timestamp = Instant.parse("2026-01-02T20:00:00Z")

        assertEquals(
            TimeAgoLabel.AbsoluteDate(
                date = LocalDate(2026, 1, 3),
                includeYear = false,
            ),
            resolveTimeAgo(timestamp, localNow, timeZone),
        )
    }

    @Test
    fun absoluteDateIncludesYearWhenLocalYearDiffers() {
        val localNow = Instant.parse("2027-01-02T12:00:00Z")
        val timestamp = Instant.parse("2026-12-20T12:00:00Z")

        assertEquals(
            TimeAgoLabel.AbsoluteDate(
                date = LocalDate(2026, 12, 20),
                includeYear = true,
            ),
            resolveTimeAgo(timestamp, localNow, timeZone),
        )
    }

    @Test
    fun absoluteDateUsesLocalDateAcrossDstTransition() {
        val newYork = TimeZoneContext.System.get("America/New_York")
        val localNow = Instant.parse("2026-03-09T04:30:00Z")
        val timestamp = localNow - 7.days

        assertEquals(
            TimeAgoLabel.AbsoluteDate(
                date = LocalDate(2026, 3, 1),
                includeYear = false,
            ),
            resolveTimeAgo(timestamp, localNow, newYork),
        )
    }

    @Test
    fun futureTimestampIsClampedToJustNow() {
        assertEquals(
            TimeAgoLabel.JustNow,
            resolveTimeAgo(now + 5.seconds, now, timeZone),
        )
        assertEquals(
            TimeAgoLabel.JustNow,
            resolveTimeAgo(now + 10.days, now, timeZone),
        )
    }

    @Test
    fun nextChangeForJustNow() {
        val timestamp = now - 9.seconds

        assertEquals(
            1.seconds,
            nextTimeAgoChange(timestamp, now, timeZone),
        )
    }

    @Test
    fun nextChangeForFutureJustNow() {
        val timestamp = now + 5.seconds

        assertEquals(
            15.seconds,
            nextTimeAgoChange(timestamp, now, timeZone),
        )
    }

    @Test
    fun nextChangeForSeconds() {
        val timestamp = now - 10.seconds - 500.milliseconds

        assertEquals(
            500.milliseconds,
            nextTimeAgoChange(timestamp, now, timeZone),
        )
    }

    @Test
    fun nextChangeForMinutes() {
        val timestamp = now - 90.seconds

        assertEquals(
            30.seconds,
            nextTimeAgoChange(timestamp, now, timeZone),
        )
    }

    @Test
    fun nextChangeForHours() {
        val timestamp = now - 1.hours - 30.minutes

        assertEquals(
            30.minutes,
            nextTimeAgoChange(timestamp, now, timeZone),
        )
    }

    @Test
    fun nextChangeForDays() {
        val timestamp = now - 2.days - 3.hours

        assertEquals(
            21.hours,
            nextTimeAgoChange(timestamp, now, timeZone),
        )
    }

    @Test
    fun nextChangeForAbsoluteDateIsNextLocalNewYear() {
        val timestamp = now - 7.days

        assertEquals(
            7.days + 4.hours,
            nextTimeAgoChange(timestamp, now, timeZone),
        )
    }

    @Test
    fun nextChangeForAbsoluteDateAtNewYear() {
        val localNow = Instant.parse("2026-12-31T16:00:00Z")
        val timestamp = localNow - 8.days

        assertEquals(
            365.days,
            nextTimeAgoChange(timestamp, localNow, timeZone),
        )
    }

    @Test
    fun nextChangeForAbsoluteDateUsesNewYearOffset() {
        val newYork = TimeZoneContext.System.get("America/New_York")
        val localNow = Instant.parse("2026-12-31T05:00:00Z")
        val timestamp = localNow - 8.days

        assertEquals(
            1.days,
            nextTimeAgoChange(timestamp, localNow, newYork),
        )
    }
}
