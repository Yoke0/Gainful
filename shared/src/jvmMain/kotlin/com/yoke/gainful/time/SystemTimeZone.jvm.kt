package com.yoke.gainful.time

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone

@Composable
internal actual fun rememberSystemTimeZone(): State<TimeZone> =
    produceState(initialValue = TimeZone.currentSystemDefault()) {
        while (true) {
            delay(60_000L)
            value = TimeZone.currentSystemDefault()
        }
    }
