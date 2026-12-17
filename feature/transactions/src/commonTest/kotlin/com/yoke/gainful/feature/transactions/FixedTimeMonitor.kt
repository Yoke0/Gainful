package com.yoke.gainful.feature.transactions

import com.yoke.gainful.common.time.TimeMonitor
import com.yoke.gainful.common.time.TimeSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Instant

class FixedTimeMonitor(
    today: LocalDate = LocalDate(2026, 12, 10),
    private val zone: TimeZone = TimeZone.of("Asia/Shanghai"),
) : TimeMonitor {
    private val instant =
        LocalDateTime(today.year, today.month.ordinal + 1, today.day, 12, 0).toInstant(zone)

    override val time: StateFlow<TimeSnapshot> =
        MutableStateFlow(TimeSnapshot(today = today, timeZone = zone))

    override fun now(): Instant = instant

    override fun timeZone(): TimeZone = zone
}
