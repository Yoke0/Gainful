package com.yoke.gainful.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LineChartAxisTest {
    @Test
    fun positiveValuesFarFromZeroKeepTheirRangeWithoutBaseline() {
        val axis = calculateLineChartAxis(listOf(100f, 110f), showBaseline = true)
        assertEquals(100f, axis.minimum)
        assertEquals(110f, axis.maximum)
        assertFalse(axis.includesBaseline)
        assertTrue(axis.normalize(0f) < 0f)
    }

    @Test
    fun negativeValuesFarFromZeroKeepTheirRangeWithoutBaseline() {
        val axis = calculateLineChartAxis(listOf(-110f, -100f), showBaseline = true)
        assertEquals(-110f, axis.minimum)
        assertEquals(-100f, axis.maximum)
        assertFalse(axis.includesBaseline)
        assertTrue(axis.normalize(0f) > 1f)
    }

    @Test
    fun crossingValuesPlaceZeroAtItsActualCoordinate() {
        val axis = calculateLineChartAxis(listOf(-20f, 80f), showBaseline = true)
        assertTrue(axis.includesBaseline)
        assertEquals(0.2f, axis.normalize(0f), 0.000001f)
        assertEquals(0f, axis.normalize(-20f))
        assertEquals(1f, axis.normalize(80f))
    }

    @Test
    fun positiveValuesNearZeroExtendTheAxisToZero() {
        val axis = calculateLineChartAxis(listOf(1f, 101f), showBaseline = true)
        assertTrue(axis.includesBaseline)
        assertEquals(0f, axis.minimum)
        assertEquals(101f, axis.maximum)
        assertEquals(0f, axis.normalize(0f))
        assertTrue(axis.normalize(1f) > 0f)
    }

    @Test
    fun negativeValuesNearZeroExtendTheAxisToZero() {
        val axis = calculateLineChartAxis(listOf(-101f, -1f), showBaseline = true)
        assertTrue(axis.includesBaseline)
        assertEquals(-101f, axis.minimum)
        assertEquals(0f, axis.maximum)
        assertEquals(1f, axis.normalize(0f))
        assertTrue(axis.normalize(-1f) < 1f)
    }

    @Test
    fun baselineAtFivePercentIsIncludedButFartherBaselineIsNot() {
        assertTrue(calculateLineChartAxis(listOf(5f, 105f), true).includesBaseline)
        assertFalse(calculateLineChartAxis(listOf(6f, 106f), true).includesBaseline)
    }

    @Test
    fun constantZeroSeriesPlacesDataAndBaselineAtTheCenter() {
        val axis = calculateLineChartAxis(listOf(0f, 0f), showBaseline = true)
        assertTrue(axis.includesBaseline)
        assertEquals(0.5f, axis.normalize(0f))
    }

    @Test
    fun constantSeriesNearOrFarFromZeroDoesNotInventAnEdgeBaseline() {
        listOf(0.001f, -0.001f, 100f, -100f).forEach { value ->
            val axis = calculateLineChartAxis(listOf(value, value), showBaseline = true)
            assertFalse(axis.includesBaseline)
            assertEquals(value, axis.minimum)
            assertEquals(value, axis.maximum)
            assertEquals(0.5f, axis.normalize(value))
        }
    }

    @Test
    fun hiddenBaselineNeverChangesTheDataRange() {
        val axis = calculateLineChartAxis(listOf(1f, 101f), showBaseline = false)
        assertFalse(axis.includesBaseline)
        assertEquals(1f, axis.minimum)
        assertEquals(101f, axis.maximum)
    }

    @Test
    fun nonzeroBaselineUsesTheSameRangeAndCoordinateRules() {
        val axis = calculateLineChartAxis(listOf(11f, 111f), showBaseline = true, baseline = 10f)
        assertTrue(axis.includesBaseline)
        assertEquals(10f, axis.minimum)
        assertEquals(0f, axis.normalize(10f))
        assertTrue(axis.normalize(11f) > 0f)
    }
}
