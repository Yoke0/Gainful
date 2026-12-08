package com.yoke.gainful.model

enum class GainLossColorScheme {
    RED_UP,
    GREEN_UP,
}

data class AppSettings(
    val refreshMinutes: Int = 3,
    val openHour: Int = 9,
    val openMinute: Int = 30,
    val closeHour: Int = 15,
    val closeMinute: Int = 0,
    val gainLossColorScheme: GainLossColorScheme = GainLossColorScheme.RED_UP,
    /** Epoch millis of the last successful transaction export, or 0 when never exported. */
    val lastExportAt: Long = 0L,
)
