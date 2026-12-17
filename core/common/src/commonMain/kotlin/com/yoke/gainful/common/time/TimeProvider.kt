package com.yoke.gainful.common.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

interface TimeProvider {
    fun now(): Instant

    fun timeZone(): TimeZone

    fun today(): LocalDate = now().toLocalDateTime(timeZone()).date

    fun nowMillis(): Long = now().toEpochMilliseconds()
}

object SystemTimeProvider : TimeProvider {
    override fun now(): Instant = Clock.System.now()

    override fun timeZone(): TimeZone = TimeZone.currentSystemDefault()
}
