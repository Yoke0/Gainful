package com.yoke.gainful.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChartTooltipTest {
    private val insets = ChartTooltipInsets(left = 0, top = 0, right = 0, bottom = 0)
    private val anchorBounds = IntRect(left = 0, top = 400, right = 400, bottom = 668)
    private val popup = IntSize(width = 220, height = 120)
    private val window = IntSize(width = 400, height = 900)

    @Test
    fun placesThePopupNextToTheSelectedPoint() {
        val result = chartTooltipPosition(anchorBounds, Offset(200f, 100f), popup, window, insets, gapPx = 12, marginPx = 8)

        assertEquals(IntOffset(90, 368), result)
        assertFalse(
            result.x <= 200 && result.x + popup.width >= 200 &&
                result.y <= 500 && result.y + popup.height >= 500,
        )
    }

    @Test
    fun avoidsCoveringTheSelectedPointWhenSpaceIsTight() {
        val result = chartTooltipPosition(anchorBounds, Offset(5f, 100f), popup, window, insets, gapPx = 12, marginPx = 8)

        assertEquals(IntOffset(8, 440), result)
        assertTrue(result.x > 5)
    }

    @Test
    fun prefersCandidatesWithFewerProtectedPoints() {
        val protectedPoints =
            listOf(
                Offset(100f, 0f),
                Offset(150f, 50f),
            )
        val result =
            chartTooltipPosition(
                anchorBounds,
                Offset(200f, 100f),
                popup,
                window,
                insets,
                gapPx = 12,
                marginPx = 8,
                protectedPoints = protectedPoints,
            )

        assertEquals(IntOffset(90, 512), result)
    }

    @Test
    fun respectsSafeDrawingInsets() {
        val safeInsets = ChartTooltipInsets(left = 12, top = 24, right = 12, bottom = 24)
        val result = chartTooltipPosition(anchorBounds, Offset(5f, 100f), popup, window, safeInsets, gapPx = 12, marginPx = 8)

        assertEquals(IntOffset(20, 440), result)
        assertTrue(result.x >= 20)
        assertTrue(result.y >= 32)
    }

    @Test
    fun constrainsOversizedContentToTheSafeWindow() {
        val shortWindow = IntSize(width = 200, height = 200)
        val safeInsets = ChartTooltipInsets(left = 12, top = 24, right = 12, bottom = 24)
        val maxSize = chartTooltipMaxSize(shortWindow, safeInsets, marginPx = 8)

        assertEquals(IntSize(160, 136), maxSize)
        for (anchor in listOf(Offset.Zero, Offset(100f, 100f), Offset(200f, 200f))) {
            val result =
                chartTooltipPosition(
                    anchorBounds = IntRect(left = 0, top = 0, right = 200, bottom = 200),
                    anchor = anchor,
                    popupSize = maxSize,
                    windowSize = shortWindow,
                    insets = safeInsets,
                    gapPx = 12,
                    marginPx = 8,
                )

            assertTrue(result.x >= safeInsets.left + 8)
            assertTrue(result.y >= safeInsets.top + 8)
            assertTrue(result.x + maxSize.width <= shortWindow.width - safeInsets.right - 8)
            assertTrue(result.y + maxSize.height <= shortWindow.height - safeInsets.bottom - 8)
        }
    }

    @Test
    fun keepsTooltipsInsideTheScreenAtEachChartCorner() {
        val safeInsets = ChartTooltipInsets(left = 12, top = 24, right = 12, bottom = 24)
        for (x in listOf(0f, 200f, 400f)) {
            for (y in listOf(0f, 134f, 268f)) {
                val result = chartTooltipPosition(anchorBounds, Offset(x, y), popup, window, safeInsets, 12, 8)
                assertTrue(result.x >= safeInsets.left + 8)
                assertTrue(result.y >= safeInsets.top + 8)
                assertTrue(result.x + popup.width <= window.width - safeInsets.right - 8)
                assertTrue(result.y + popup.height <= window.height - safeInsets.bottom - 8)
            }
        }
    }
}
