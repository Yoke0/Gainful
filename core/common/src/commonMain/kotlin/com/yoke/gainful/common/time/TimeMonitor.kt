package com.yoke.gainful.common.time

import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

data class TimeSnapshot(
    val today: LocalDate,
    val timeZone: TimeZone,
)

interface TimeMonitor : TimeProvider {
    val time: StateFlow<TimeSnapshot>
}
