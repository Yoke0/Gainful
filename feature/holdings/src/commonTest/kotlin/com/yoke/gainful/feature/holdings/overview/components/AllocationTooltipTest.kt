package com.yoke.gainful.feature.holdings.overview.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AllocationTooltipTest {
    @Test
    fun labelCombinesNameAndFormattedPercentage() {
        assertEquals("宁德时代 58.50%", allocationTooltipLabel("宁德时代", 58.5f))
        assertEquals("五粮液 14.30%", allocationTooltipLabel("五粮液", 14.3f))
    }

    @Test
    fun tooltipShowsForHiddenOrTruncatedLabelsOnly() {
        assertTrue(shouldShowAllocationTooltip(labelVisible = false, labelTruncated = false))
        assertTrue(shouldShowAllocationTooltip(labelVisible = true, labelTruncated = true))
        assertFalse(shouldShowAllocationTooltip(labelVisible = true, labelTruncated = false))
    }
}
