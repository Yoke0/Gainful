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
}
