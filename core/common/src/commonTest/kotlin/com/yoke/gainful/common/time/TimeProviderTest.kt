package com.yoke.gainful.common.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class TimeProviderTest {
    @Test
    fun todayUsesProviderTimeZone() {
        val provider =
            FixedTimeProvider(
                instant = Instant.parse("2026-12-17T16:30:00Z"),
                zone = TimeZone.of("Asia/Shanghai"),
            )

        assertEquals(LocalDate(2026, 12, 18), provider.today())
    }

    @Test
    fun nowMillisUsesProviderInstant() {
        val instant = Instant.parse("2026-12-17T16:30:00Z")
        val provider = FixedTimeProvider(instant, TimeZone.UTC)

        assertEquals(instant.toEpochMilliseconds(), provider.nowMillis())
    }

    private class FixedTimeProvider(
        private val instant: Instant,
        private val zone: TimeZone,
    ) : TimeProvider {
        override fun now(): Instant = instant

        override fun timeZone(): TimeZone = zone
    }
}
