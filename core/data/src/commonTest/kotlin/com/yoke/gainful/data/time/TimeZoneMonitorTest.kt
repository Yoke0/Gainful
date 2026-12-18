package com.yoke.gainful.data.time

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class TimeZoneMonitorTest {
    @Test
    fun emitsCurrentAndUpdatedTimeZone() =
        runTest {
            val monitor = TestTimeZoneMonitor(defaultTimeZone = TimeZone.of("Asia/Shanghai"))

            assertEquals(TimeZone.of("Asia/Shanghai"), monitor.currentTimeZone.first())

            monitor.setTimeZone(TimeZone.UTC)

            assertEquals(TimeZone.UTC, monitor.currentTimeZone.first())
        }
}
