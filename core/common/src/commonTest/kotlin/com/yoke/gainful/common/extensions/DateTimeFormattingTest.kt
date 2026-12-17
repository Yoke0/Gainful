package com.yoke.gainful.common.extensions

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DateTimeFormattingTest {
    private val timeZone = TimeZone.of("Asia/Shanghai")

    @Test
    fun pad2SingleDigit() {
        assertEquals("01", 1.pad2())
        assertEquals("09", 9.pad2())
    }

    @Test
    fun pad2DoubleDigit() {
        assertEquals("10", 10.pad2())
        assertEquals("59", 59.pad2())
    }

    @Test
    fun pad2Zero() {
        assertEquals("00", 0.pad2())
    }

    @Test
    fun formatLocalizedDateConvertsEpochMillisToYyyyMmDd() {
        val epoch = referenceInstant("2025-01-15T12:30:00")
        assertEquals("2025-01-15", epoch.formatLocalizedDate(timeZone))
    }

    @Test
    fun formatLocalizedDateUsesExplicitTimeZone() {
        val epoch = referenceInstant("2025-01-15T00:30:00")
        assertEquals("2025-01-15", epoch.formatLocalizedDate(timeZone))
        assertEquals("2025-01-14", epoch.formatLocalizedDate(TimeZone.UTC))
    }

    @Test
    fun formatLocalizedMonthDayKeepsMonthAndDay() {
        val epoch = referenceInstant("2025-07-10T10:15:00")
        assertEquals("07-10", epoch.formatLocalizedMonthDay(timeZone))
    }

    @Test
    fun localYearUsesLocalCalendarYear() {
        val epoch = referenceInstant("2025-07-10T10:15:00")
        assertEquals(2025, epoch.localYear(timeZone))
    }

    @Test
    fun formatLocalizedDateTimeConvertsEpochMillis() {
        val epoch = referenceInstant("2025-06-20T08:15:30")
        assertEquals("2025-06-20 08:15:30", epoch.formatLocalizedDateTime(timeZone))
    }

    @Test
    fun formatLocalizedMonthDayTimeKeepsMonthDayAndTime() {
        val epoch = referenceInstant("2025-07-10T10:15:00")
        assertEquals("07-10 10:15", epoch.formatLocalizedMonthDayTime(timeZone))
    }

    @Test
    fun parseLocalizedDateTimeToEpochMillisProducesMillis() {
        val millis = "2025-03-10 14:25:00".parseLocalizedDateTimeToEpochMillis(timeZone)
        assertTrue(millis > 0)
    }

    @Test
    fun tryParseAcceptsFullDatetime() {
        assertNotNull("2025-01-01 12:00:00".tryParseLocalizedDateTimeToEpochMillis(timeZone))
    }

    @Test
    fun tryParseAcceptsMinuteOnlyDatetime() {
        assertNotNull("2025-01-01 12:00".tryParseLocalizedDateTimeToEpochMillis(timeZone))
    }

    @Test
    fun tryParseAcceptsDateOnly() {
        assertNotNull("2025-01-01".tryParseLocalizedDateTimeToEpochMillis(timeZone))
    }

    @Test
    fun tryParseAcceptsTSeparator() {
        assertNotNull("2025-01-01T12:00:00".tryParseLocalizedDateTimeToEpochMillis(timeZone))
    }

    @Test
    fun tryParseWithFractionalSeconds() {
        assertNotNull("2025-01-01 12:00:00.123".tryParseLocalizedDateTimeToEpochMillis(timeZone))
    }

    @Test
    fun tryParseRejectsBlank() {
        assertNull("".tryParseLocalizedDateTimeToEpochMillis(timeZone))
        assertNull("  ".tryParseLocalizedDateTimeToEpochMillis(timeZone))
    }

    @Test
    fun tryParseRejectsGarbage() {
        assertNull("not a date".tryParseLocalizedDateTimeToEpochMillis(timeZone))
        assertNull("abc-def-ghi".tryParseLocalizedDateTimeToEpochMillis(timeZone))
    }

    @Test
    fun tryParseRejectsInvalidMonth() {
        assertNull("2025-13-01 12:00:00".tryParseLocalizedDateTimeToEpochMillis(timeZone))
    }

    private fun referenceInstant(localDateTimeString: String): Long {
        return LocalDateTime.parse(localDateTimeString).toInstant(timeZone).toEpochMilliseconds()
    }
}
