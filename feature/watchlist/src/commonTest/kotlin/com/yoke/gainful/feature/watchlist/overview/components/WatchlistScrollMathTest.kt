package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.ui.unit.Density
import com.yoke.gainful.ui.StockRowHeight
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WatchlistScrollMathTest {
    private val band = 84f
    private val hysteresis = 20f

    @Test
    fun coverHeightTracksHiddenDistanceUpToRowHeight() {
        assertEquals(0f, edgeCoverHeightPx(0f, 68f))
        assertEquals(30f, edgeCoverHeightPx(30f, 68f))
        assertEquals(68f, edgeCoverHeightPx(120f, 68f))
        assertEquals(0f, edgeCoverHeightPx(-12f, 68f))
        assertEquals(0f, edgeCoverHeightPx(20f, 0f))
    }

    @Test
    fun coverShaderGeometryStaysStableForSubpixelAndSmallHeights() {
        val width = 996f
        val radius = EDGE_COVER_GRADIENT_RADIUS
        val centerY = 1f - radius
        assertTrue(EdgeCoverNormalizedHalfWidth.isFinite())
        for (height in listOf(0.1f, 1f, 4f, 18f, 68f, 179f)) {
            val scaleX = width / (2f * EdgeCoverNormalizedHalfWidth)
            val sideX = width / 2f / scaleX
            val sideY = height * (1f - EDGE_COVER_ARC_DEPTH) / height
            val tipY = height / height
            // The centre tip and both side tips reach exactly zero alpha at radius = 2.
            assertEquals(radius, tipY - centerY, absoluteTolerance = 0.000001f)
            val sideDistance = sqrt(sideX * sideX + (sideY - centerY) * (sideY - centerY))
            assertEquals(radius, sideDistance, absoluteTolerance = 0.000001f)
            assertEquals(0f, edgeCoverAlphaFraction(sideDistance - (radius - 1f)), absoluteTolerance = 0.000001f)
            assertEquals(0.5f, -centerY / radius)
        }
    }

    @Test
    fun coverAlphaEasesIntoFullTransparency() {
        assertEquals(1f, edgeCoverAlphaFraction(0f))
        assertEquals(0.84375f, edgeCoverAlphaFraction(0.25f))
        assertEquals(0.5f, edgeCoverAlphaFraction(0.5f))
        assertEquals(0.15625f, edgeCoverAlphaFraction(0.75f))
        assertEquals(0f, edgeCoverAlphaFraction(1f))
        assertEquals(1f, edgeCoverAlphaFraction(-1f))
        assertEquals(0f, edgeCoverAlphaFraction(2f))
    }

    @Test
    fun autoScrollStartsOnlyInsideTheBand() {
        assertEquals(0, autoScrollDirection(0, 300f, 300f, band, hysteresis))
        assertEquals(0, autoScrollDirection(0, 84f, 84f, band, hysteresis))
        assertEquals(-1, autoScrollDirection(0, 83f, 300f, band, hysteresis))
        assertEquals(1, autoScrollDirection(0, 300f, 83f, band, hysteresis))
    }

    @Test
    fun autoScrollKeepsDirectionUntilHysteresisIsCrossed() {
        assertEquals(-1, autoScrollDirection(-1, 100f, 300f, band, hysteresis))
        assertEquals(-1, autoScrollDirection(-1, 104f, 300f, band, hysteresis))
        assertEquals(0, autoScrollDirection(-1, 105f, 300f, band, hysteresis))
        assertEquals(1, autoScrollDirection(1, 300f, 100f, band, hysteresis))
        assertEquals(1, autoScrollDirection(1, 300f, 104f, band, hysteresis))
        assertEquals(0, autoScrollDirection(1, 300f, 105f, band, hysteresis))
    }

    @Test
    fun overlappingBandsRetainDirectionNearTheirMidpoint() {
        assertEquals(1, autoScrollDirection(1, 50f, 40f, band, hysteresis))
        assertEquals(-1, autoScrollDirection(-1, 50f, 40f, band, hysteresis))
    }

    @Test
    fun overlappingBandsChooseTheNearerEdgeAndCanReverse() {
        assertEquals(1, autoScrollDirection(0, 75f, 25f, band, hysteresis))
        assertEquals(-1, autoScrollDirection(0, 25f, 75f, band, hysteresis))
        assertEquals(0, autoScrollDirection(0, 50f, 50f, band, hysteresis))
        assertEquals(1, autoScrollDirection(-1, 75f, 25f, band, hysteresis))
        assertEquals(-1, autoScrollDirection(1, 25f, 75f, band, hysteresis))
        assertEquals(1, autoScrollDirection(-1, 300f, 25f, band, hysteresis))
        assertEquals(0, autoScrollDirection(0, 0f, 0f, 0f, hysteresis))
    }

    @Test
    fun rowGeometryMatchesRoundedLayoutAtFractionalDensity() {
        val density = Density(2.625f)
        val rowHeight = watchlistRowHeightPx(density)
        assertEquals(179f, rowHeight)
        val measuredRowHeight = with(density) { StockRowHeight.roundToPx() }
        assertEquals((30 * measuredRowHeight).toFloat(), 30 * rowHeight)
        val ids = List(40) { it.toString() }
        val drag = WatchlistDrag(ids, 0).moveBy(30 * rowHeight, rowHeight)
        assertEquals(30, drag.targetIndex)
        assertEquals(5_370f, drag.offset)
    }

    @Test
    fun frameScaleTracksHighRefreshRatesAndBoundsStalls() {
        for (refreshRate in listOf(60, 120, 144, 240)) {
            val interval = 1_000_000_000L / refreshRate
            assertEquals(60f / refreshRate, autoScrollFrameScale(interval), absoluteTolerance = 0.0001f)
        }
        assertEquals(0f, autoScrollFrameScale(0L))
        assertEquals(0f, autoScrollFrameScale(-1L))
        assertEquals(2f, autoScrollFrameScale(1_000_000_000L))
    }

    @Test
    fun intensityRampsFromBandEdgeToViewportEdge() {
        assertEquals(0f, autoScrollIntensity(band, band))
        assertEquals(0.5f, autoScrollIntensity(band / 2f, band))
        assertEquals(1f, autoScrollIntensity(0f, band))
        assertEquals(1f, autoScrollIntensity(-20f, band))
        assertEquals(0f, autoScrollIntensity(0f, 0f))
    }

    @Test
    fun stepGrowsQuadraticallyTowardsTheEdge() {
        assertEquals(1.2f, autoScrollStepDp(0f))
        assertEquals(3.15f, autoScrollStepDp(0.5f), absoluteTolerance = 0.0001f)
        assertEquals(9f, autoScrollStepDp(1f))
        assertEquals(1.2f, autoScrollStepDp(-1f))
        assertEquals(9f, autoScrollStepDp(2f))
    }
}
