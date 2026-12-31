package com.yoke.gainful.model

/** Preferences owned by one local account and changed when the active account changes. */
data class AccountSettings(
    val refreshMinutes: Int = 3,
    val openHour: Int = 9,
    val openMinute: Int = 30,
    val closeHour: Int = 15,
    val closeMinute: Int = 0,
    val gainLossColorScheme: GainLossColorScheme = GainLossColorScheme.RED_UP,
    /** Epoch millis of the last successful transaction export, or 0 when never exported. */
    val lastExportAt: Long = 0L,
    /** Epoch millis of the last completed full quote refresh cycle, or 0 when never refreshed. */
    val lastQuoteRefreshAt: Long = 0L,
)
