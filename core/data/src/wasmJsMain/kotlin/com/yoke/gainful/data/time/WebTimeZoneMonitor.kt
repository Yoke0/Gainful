package com.yoke.gainful.data.time

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlin.time.Duration.Companion.milliseconds

internal class WebTimeZoneMonitor : TimeZoneMonitor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val currentTimeZone: Flow<TimeZone> =
        flow {
            while (currentCoroutineContext().isActive) {
                emit(TimeZoneContext.System.currentTimeZone())
                delay(POLL_INTERVAL_MS.milliseconds)
            }
        }.shareTimeZoneChanges(scope)

    private companion object {
        const val POLL_INTERVAL_MS = 60_000L
    }
}
