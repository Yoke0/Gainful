package com.yoke.gainful.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import com.yoke.gainful.common.extensions.millisUntilNextLocalMidnight
import com.yoke.gainful.common.time.SystemTimeProvider
import com.yoke.gainful.common.time.TimeProvider
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

val LocalTimeProvider = staticCompositionLocalOf<TimeProvider> { SystemTimeProvider }

val LocalCurrentTimeZone = compositionLocalOf<TimeZone> { TimeZone.currentSystemDefault() }

@Composable
fun rememberToday(): State<LocalDate> {
    val timeProvider = LocalTimeProvider.current
    val timeZone = LocalCurrentTimeZone.current
    return produceState(
        initialValue = timeProvider.now().toLocalDateTime(timeZone).date,
        timeProvider,
        timeZone,
    ) {
        while (true) {
            val now = timeProvider.now()
            value = now.toLocalDateTime(timeZone).date
            delay(now.millisUntilNextLocalMidnight(timeZone))
        }
    }
}

@Composable
fun rememberMinuteNow(): State<Long> {
    val timeProvider = LocalTimeProvider.current
    return produceState(
        initialValue = timeProvider.nowMillis(),
        timeProvider,
    ) {
        while (true) {
            value = timeProvider.nowMillis()
            delay(60_000L)
        }
    }
}
