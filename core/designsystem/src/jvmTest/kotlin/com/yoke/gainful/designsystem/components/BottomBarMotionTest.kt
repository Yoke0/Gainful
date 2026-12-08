package com.yoke.gainful.designsystem.components

import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class BottomBarMotionTest {
    @Test
    fun pillTravelsFromStartInBothLayoutDirections() {
        for (index in 0..4) {
            assertEquals(index * 64f, bottomBarPillTranslation(index.toFloat(), 64f, LayoutDirection.Ltr), 1e-3f)
            assertEquals(-index * 64f, bottomBarPillTranslation(index.toFloat(), 64f, LayoutDirection.Rtl), 1e-3f)
        }
    }

    @Test
    fun rtlPillRemainsInsideTheBarAtEverySelectedTab() {
        val tabWidth = 64f
        val barWidth = tabWidth * 5
        for (index in 0..4) {
            // Box's TopStart places the untranslated RTL pill at the right edge.
            val left = barWidth - tabWidth + bottomBarPillTranslation(index.toFloat(), tabWidth, LayoutDirection.Rtl)
            assertEquals((4 - index) * tabWidth, left)
        }
    }

    @Test
    fun pillKeepsFractionalProgressAndAdaptsToTabWidth() {
        assertEquals(96f, bottomBarPillTranslation(1.5f, 64f, LayoutDirection.Ltr))
        assertEquals(-96f, bottomBarPillTranslation(1.5f, 64f, LayoutDirection.Rtl))
        assertEquals(-144f, bottomBarPillTranslation(1.5f, 96f, LayoutDirection.Rtl))
    }
}
