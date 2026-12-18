package com.yoke.gainful.feature.holdings.overview.components

import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.ui.TreemapItem
import com.yoke.gainful.ui.computeTreemapRects
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AllocationItemTest {
    @Test
    fun sortsByMarketValueAndAssignsColors() {
        val holdings =
            listOf(
                holding(assetId = "a", name = "A", price = 10.0, quantity = 20.0),
                holding(assetId = "b", name = "B", price = 30.0, quantity = 10.0),
                holding(assetId = "c", name = "C", price = 5.0, quantity = 10.0),
            )

        val items = buildAllocationItems(holdings, totalValue = 500.0)

        assertEquals(listOf("b", "a", "c"), items.map { it.assetId })
        assertEquals(listOf(60f, 40f, 10f), items.map { it.percentage })
        assertEquals(AllocationColors.take(3), items.map { it.color })
    }

    @Test
    fun filtersZeroWeightAndHandlesEmptyPortfolio() {
        val holdings =
            listOf(
                holding(assetId = "a", name = "A", price = 10.0, quantity = 10.0),
                holding(assetId = "b", name = "B", price = 0.0, quantity = 10.0),
            )

        assertEquals(listOf("a"), buildAllocationItems(holdings, 100.0).map { it.assetId })
        assertTrue(buildAllocationItems(holdings, 0.0).isEmpty())
        assertTrue(buildAllocationItems(emptyList(), 100.0).isEmpty())
    }

    @Test
    fun formatsPercentageWithTwoDecimals() {
        assertEquals("58.00", 58.0f.formatPercentage())
        assertEquals("3.00", 3.0f.formatPercentage())
        assertEquals("0.40", 0.4f.formatPercentage())
        assertEquals("0.04", 0.04f.formatPercentage())
        assertEquals("100.00", 100.0f.formatPercentage())
        assertEquals("12.35", 12.345f.formatPercentage())
        assertEquals("12.34", 12.344f.formatPercentage())
    }

    @Test
    fun blockTypographyClampsAndHidesTinyBlocks() {
        val large = allocationBlockTypography(widthPx = 300f, heightPx = 300f, density = 1f)
        assertEquals(26f, large.nameSp)
        assertTrue(abs(16.12f - large.pctSp) < 0.01f)
        assertTrue(abs(8.84f - large.paddingDp) < 0.01f)
        assertTrue(large.visible)

        val tiny = allocationBlockTypography(widthPx = 30f, heightPx = 20f, density = 1f)
        assertEquals(9f, tiny.nameSp)
        assertEquals(7f, tiny.pctSp)
        assertEquals(4f, tiny.paddingDp)
        assertFalse(tiny.visible)

        val scaled = allocationBlockTypography(widthPx = 600f, heightPx = 600f, density = 2f)
        assertEquals(26f, scaled.nameSp)
        assertTrue(abs(16.12f - scaled.pctSp) < 0.01f)
        assertTrue(scaled.visible)
    }

    @Test
    fun treemapLayoutFillsContainerAndKeepsGaps() {
        val items =
            listOf(
                TreemapItem("A", 58f, "a"),
                TreemapItem("B", 14f, "b"),
                TreemapItem("C", 10f, "c"),
                TreemapItem("D", 10f, "d"),
                TreemapItem("E", 3f, "e"),
                TreemapItem("F", 3f, "f"),
                TreemapItem("G", 2f, "g"),
            )

        val rects = computeTreemapRects(items, 0f, 0f, 1000f, 600f, gapPx = 3f)

        assertEquals(items.size, rects.size)
        rects.forEach { rect ->
            assertTrue(rect.x >= -0.001f)
            assertTrue(rect.y >= -0.001f)
            assertTrue(rect.x + rect.width <= 1000.001f)
            assertTrue(rect.y + rect.height <= 600.001f)
            assertTrue(rect.width > 0f)
            assertTrue(rect.height > 0f)
        }
        rects.forEachIndexed { index, first ->
            rects.drop(index + 1).forEach { second ->
                val overlapWidth =
                    (minOf(first.x + first.width, second.x + second.width) - maxOf(first.x, second.x)).coerceAtLeast(0f)
                val overlapHeight =
                    (minOf(first.y + first.height, second.y + second.height) - maxOf(first.y, second.y)).coerceAtLeast(0f)
                assertTrue(overlapWidth * overlapHeight <= 1f)
            }
        }
    }

    @Test
    fun treemapLayoutHandlesSingleAndZeroTotal() {
        val single = computeTreemapRects(listOf(TreemapItem("A", 100f)), 0f, 0f, 400f, 200f)
        assertEquals(1, single.size)
        assertEquals(400f, single.single().width)
        assertEquals(200f, single.single().height)

        val zero = computeTreemapRects(listOf(TreemapItem("A", 0f), TreemapItem("B", 0f)), 0f, 0f, 400f, 200f)
        assertEquals(2, zero.size)
        assertTrue(zero.all { abs(it.width - 200f) < 0.001f })
        assertTrue(zero.all { abs(it.height - 200f) < 0.001f })
    }

    private fun holding(
        assetId: String,
        name: String,
        price: Double,
        quantity: Double,
    ) = HoldingDisplay(
        id = assetId,
        assetId = assetId,
        code = assetId.uppercase(),
        name = name,
        quantity = quantity,
        averageCost = price,
        currentPrice = price,
        preClose = price,
        changePercent = 0.0,
        changeAmount = 0.0,
    )
}
