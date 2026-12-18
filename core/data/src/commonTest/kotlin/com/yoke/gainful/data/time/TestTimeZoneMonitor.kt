package com.yoke.gainful.data.time

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.TimeZone

class TestTimeZoneMonitor(
    defaultTimeZone: TimeZone = TimeZone.of("Asia/Shanghai"),
) : TimeZoneMonitor {
    private val timeZoneFlow = MutableStateFlow(defaultTimeZone)

    override val currentTimeZone: Flow<TimeZone> = timeZoneFlow

    fun setTimeZone(timeZone: TimeZone) {
        timeZoneFlow.value = timeZone
    }
}
