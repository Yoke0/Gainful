package com.yoke.gainful.data.time

import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.TimeZone

/**
 * Reports the device's current time zone.
 *
 * The flow emits the current zone immediately and then whenever the system time zone changes.
 */
interface TimeZoneMonitor {
    val currentTimeZone: Flow<TimeZone>
}
