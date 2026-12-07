package com.yoke.gainful.feature.watchlist.overview

import com.yoke.gainful.model.WatchlistItem
import kotlin.test.Test
import kotlin.test.assertEquals

class WatchlistMoveItemTest {
    @Test
    fun moveItem_reordersAndKeepsSize() {
        val items = listOf(item("a"), item("b"), item("c"))

        assertEquals(listOf("b", "a", "c"), moveItem(items, fromIndex = 0, toIndex = 1).map { it.quoteId })
        assertEquals(listOf("a", "c", "b"), moveItem(items, fromIndex = 1, toIndex = 2).map { it.quoteId })
        assertEquals(listOf("a", "b", "c"), moveItem(items, fromIndex = 1, toIndex = 1).map { it.quoteId })
        assertEquals(listOf("a", "b", "c"), moveItem(items, fromIndex = -1, toIndex = 2).map { it.quoteId })
    }

    private fun item(quoteId: String) =
        WatchlistItem(
            quoteId = quoteId,
            code = quoteId.uppercase(),
            name = quoteId,
        )
}
