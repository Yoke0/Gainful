package com.yoke.gainful.designsystem.components

import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NavIconGeometryTest {
    @Test
    fun starAlternatesOuterAndInnerRadius() {
        val points = starPoints(cx = 12f, cy = 12.4f, outer = 9f, inner = 4f)

        assertEquals(10, points.size)
        assertEquals(12f, points.first().x, 1e-3f)
        assertEquals(3.4f, points.first().y, 1e-3f)
        points.forEachIndexed { index, point ->
            val expected = if (index % 2 == 0) 9f else 4f
            assertEquals(expected, hypot(point.x - 12f, point.y - 12.4f), 1e-3f)
        }
    }

    @Test
    fun gearHasFourPointsPerToothInsideTheGrid() {
        val points = gearPoints(cx = 12f, cy = 12f, outer = 9.5f, root = 6.3f, teeth = 6, tipHalfAngle = 9f, rootHalfAngle = 13f)

        assertEquals(24, points.size)
        assertTrue(points.all { it.x in 2.5f..21.5f && it.y in 2.5f..21.5f })
    }

    @Test
    fun overshootEasingEndsAtOneButPassesItInBetween() {
        val easing = NavMotion.Overshoot

        assertEquals(0f, easing.transform(0f), 1e-3f)
        assertEquals(1f, easing.transform(1f), 1e-3f)
        assertTrue(easing.transform(0.6f) > 1f)
    }
}
