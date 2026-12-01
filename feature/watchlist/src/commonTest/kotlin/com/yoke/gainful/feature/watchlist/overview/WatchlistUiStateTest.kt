package com.yoke.gainful.feature.watchlist.overview

import com.yoke.gainful.model.WatchlistItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchlistUiStateTest {
    @Test
    fun visibleItems_filtersHoldingsWhenShowHoldingsIsOff() {
        val state = WatchlistUiState(items = listOf(item("a", holding = true), item("b"), item("c", holding = true)))

        assertEquals(3, state.totalCount)
        assertEquals(listOf("a", "b", "c"), state.visibleItems.map { it.quoteId })

        val filtered = state.copy(showHoldings = false)
        assertEquals(listOf("b"), filtered.visibleItems.map { it.quoteId })
        assertEquals(3, filtered.totalCount)
        assertEquals(1, filtered.visibleCount)
    }

    @Test
    fun canEdit_requiresHoldingsVisibleAndNonEmptyList() {
        val state = WatchlistUiState(items = listOf(item("a", holding = true), item("b")))

        assertTrue(state.canEdit)
        assertFalse(state.copy(showHoldings = false).copy(items = listOf(item("a", holding = true))).canEdit)
        assertFalse(state.copy(items = emptyList()).canEdit)
    }

    @Test
    fun isFilteredEmpty_detectsOnlyHoldingsVisible() {
        val holdingsOnly = WatchlistUiState(items = listOf(item("a", holding = true)), showHoldings = false)
        assertTrue(holdingsOnly.isFilteredEmpty)

        val withNonHolding = holdingsOnly.copy(items = holdingsOnly.items + item("b"))
        assertFalse(withNonHolding.isFilteredEmpty)
    }

    @Test
    fun moveItem_reordersAndKeepsSize() {
        val items = listOf(item("a"), item("b"), item("c"))

        assertEquals(listOf("b", "a", "c"), moveItem(items, fromIndex = 0, toIndex = 1).map { it.quoteId })
        assertEquals(listOf("a", "c", "b"), moveItem(items, fromIndex = 1, toIndex = 2).map { it.quoteId })
        assertEquals(listOf("a", "b", "c"), moveItem(items, fromIndex = 1, toIndex = 1).map { it.quoteId })
        assertEquals(listOf("a", "b", "c"), moveItem(items, fromIndex = -1, toIndex = 2).map { it.quoteId })
    }

    private fun item(
        quoteId: String,
        holding: Boolean = false,
    ) = WatchlistItem(
        quoteId = quoteId,
        code = quoteId.uppercase(),
        name = quoteId,
        isHolding = holding,
    )
}
