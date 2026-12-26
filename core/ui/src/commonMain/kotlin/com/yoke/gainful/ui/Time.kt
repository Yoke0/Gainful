package com.yoke.gainful.ui

import androidx.compose.runtime.compositionLocalOf
import kotlinx.datetime.TimeZoneContext

/**
 * The device time zone observed by the app's time zone monitor.
 *
 * The app root provides the observed zone; the fallback exists for previews and tests.
 */
val LocalTimeZone = compositionLocalOf { TimeZoneContext.System.currentTimeZone() }
