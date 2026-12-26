package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AllocationPanelLayoutTest {
    @Test
    fun usesCardBounds() {
        val cardBounds = AllocationPanelBounds(leftPx = 120, widthPx = 800)

        assertEquals(
            cardBounds,
            resolveAllocationPanelBounds(cardBounds, rootWidthPx = 1000),
        )
    }

    @Test
    fun boundsAreClampedToRootWidth() {
        assertEquals(
            AllocationPanelBounds(leftPx = 0, widthPx = 1000),
            resolveAllocationPanelBounds(
                AllocationPanelBounds(leftPx = 0, widthPx = 1200),
                rootWidthPx = 1000,
            ),
        )
        assertEquals(
            AllocationPanelBounds(leftPx = 200, widthPx = 800),
            resolveAllocationPanelBounds(
                AllocationPanelBounds(leftPx = 900, widthPx = 800),
                rootWidthPx = 1000,
            ),
        )
    }

    @Test
    fun missingOrEmptyBoundsFallBackToFullWindow() {
        assertNull(resolveAllocationPanelBounds(null, rootWidthPx = 1000))
        assertNull(
            resolveAllocationPanelBounds(
                AllocationPanelBounds(leftPx = 0, widthPx = 0),
                rootWidthPx = 1000,
            ),
        )
        assertNull(
            resolveAllocationPanelBounds(
                AllocationPanelBounds(leftPx = 0, widthPx = 800),
                rootWidthPx = 0,
            ),
        )
    }

    @Test
    fun panelWidthUsesWideLayoutFromSixHundredDp() {
        assertFalse(allocationUsesWideLayout(599.dp))
        assertTrue(allocationUsesWideLayout(600.dp))
    }
}
