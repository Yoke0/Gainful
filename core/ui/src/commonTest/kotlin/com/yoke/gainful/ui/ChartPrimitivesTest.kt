package com.yoke.gainful.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ChartPrimitivesTest {
    @Test
    fun progressRailFillsTheTrackWhenEverythingIsVisible() {
        val progress = chartProgress(visibleCount = 100, totalCount = 100, pan = 0f, maxPan = 0f, trackWidth = 300f, minThumbWidth = 16f)

        assertEquals(300f, progress.thumbWidth, 0.01f)
        assertEquals(0f, progress.thumbLeft, 0.01f)
    }

    @Test
    fun progressRailTracksTheVisibleWindowAndPan() {
        val start = chartProgress(visibleCount = 20, totalCount = 100, pan = 0f, maxPan = 80f, trackWidth = 300f, minThumbWidth = 16f)
        assertEquals(60f, start.thumbWidth, 0.01f)
        assertEquals(0f, start.thumbLeft, 0.01f)

        val end = chartProgress(visibleCount = 20, totalCount = 100, pan = 80f, maxPan = 80f, trackWidth = 300f, minThumbWidth = 16f)
        assertEquals(240f, end.thumbLeft, 0.01f)
    }

    @Test
    fun progressRailKeepsAMinimumThumbAndClampsInvalidInputs() {
        val tiny = chartProgress(visibleCount = 1, totalCount = 1000, pan = 0f, maxPan = 10f, trackWidth = 300f, minThumbWidth = 16f)
        assertEquals(16f, tiny.thumbWidth, 0.01f)
        assertEquals(0f, tiny.thumbLeft, 0.01f)

        val empty = chartProgress(visibleCount = 0, totalCount = 0, pan = 0f, maxPan = 0f, trackWidth = 300f, minThumbWidth = 16f)
        assertEquals(0f, empty.thumbWidth, 0.01f)
        assertEquals(0f, empty.thumbLeft, 0.01f)
    }

    @Test
    fun axisDecimalsFollowTheVisibleRange() {
        assertEquals(0, chartAxisDecimals(100.0))
        assertEquals(1, chartAxisDecimals(10.0))
        assertEquals(2, chartAxisDecimals(9.99))
    }

    @Test
    fun spanDaysFallsBackForInvalidDates() {
        assertEquals(30L, chartSpanDays("2024-01-01", "2024-01-31"))
        assertEquals(1L, chartSpanDays("invalid", "2024-01-31"))
    }
}
