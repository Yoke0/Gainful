package com.yoke.gainful.feature.dashboard

import com.yoke.gainful.common.time.TimeProvider
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

internal class FixedTimeProvider(
    private val instant: Instant,
    private val zone: TimeZone,
) : TimeProvider {
    override fun now(): Instant = instant

    override fun timeZone(): TimeZone = zone
}
