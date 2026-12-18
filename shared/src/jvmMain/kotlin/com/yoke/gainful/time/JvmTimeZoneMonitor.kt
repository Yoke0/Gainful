package com.yoke.gainful.time

import com.yoke.gainful.data.time.TimeZoneMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.datetime.TimeZone

class JvmTimeZoneMonitor : TimeZoneMonitor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val currentTimeZone: Flow<TimeZone> =
        flow {
            while (currentCoroutineContext().isActive) {
                emit(TimeZone.currentSystemDefault())
                delay(POLL_INTERVAL_MS)
            }
        }.shareTimeZoneChanges(scope)

    private companion object {
        const val POLL_INTERVAL_MS = 60_000L
    }
}
