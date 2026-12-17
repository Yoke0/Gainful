package com.yoke.gainful.time

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import kotlinx.datetime.TimeZone

@Composable
internal expect fun rememberSystemTimeZone(): State<TimeZone>
