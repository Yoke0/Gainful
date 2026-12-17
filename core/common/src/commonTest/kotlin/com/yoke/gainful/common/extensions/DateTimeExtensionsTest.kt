package com.yoke.gainful.common.extensions

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class DateTimeExtensionsTest {
    @Test
    fun convertsInstantAndEpochMillisToLocalDate() {
        val instant = Instant.parse("2026-12-17T16:30:00Z")
        val zone = TimeZone.of("Asia/Shanghai")

        assertEquals(LocalDate(2026, 12, 18), instant.toLocalDate(zone))
        assertEquals(LocalDate(2026, 12, 18), instant.toEpochMilliseconds().toLocalDate(zone))
    }

    @Test
    fun convertsLocalDateToStartOfDayEpochMillis() {
        val zone = TimeZone.of("Asia/Shanghai")

        assertEquals(
            Instant.parse("2026-12-17T16:00:00Z").toEpochMilliseconds(),
            LocalDate(2026, 12, 18).toEpochMillisAtStartOfDay(zone),
        )
    }

    @Test
    fun millisUntilNextMidnightHandlesDst() {
        val zone = TimeZone.of("America/New_York")
        val now = Instant.parse("2026-03-08T05:00:00Z")

        assertEquals(23 * 60 * 60 * 1000L, now.millisUntilNextLocalMidnight(zone))
    }

    @Test
    fun millisUntilNextMidnightHandlesLastMillisecond() {
        val zone = TimeZone.of("Asia/Shanghai")
        val now = Instant.parse("2026-12-17T15:59:59.999Z")

        assertEquals(1L, now.millisUntilNextLocalMidnight(zone))
    }
}
