package com.yoke.gainful.time

import com.yoke.gainful.common.time.SystemTimeProvider
import com.yoke.gainful.common.time.TimeMonitor
import com.yoke.gainful.common.time.TimeSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

abstract class SystemTimeMonitor : TimeMonitor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _time = MutableStateFlow(currentSnapshot())
    override val time: StateFlow<TimeSnapshot> = _time.asStateFlow()

    init {
        scope.launch {
            while (isActive) {
                delay(60_000L)
                refresh()
            }
        }
    }

    protected fun refresh() {
        val next = currentSnapshot()
        if (next != _time.value) {
            _time.value = next
        }
    }

    override fun now(): Instant = SystemTimeProvider.now()

    override fun timeZone(): TimeZone = SystemTimeProvider.timeZone()

    private fun currentSnapshot(): TimeSnapshot {
        val timeZone = SystemTimeProvider.timeZone()
        return TimeSnapshot(
            today = SystemTimeProvider.now().toLocalDateTime(timeZone).date,
            timeZone = timeZone,
        )
    }
}
