package com.yoke.gainful.feature.watchlist.overview.components

import com.yoke.gainful.feature.watchlist.overview.moveItem

/** A drag is tied to an exact list order, not an index that may later belong to another row. */
internal data class WatchlistDrag(
    val quoteIds: List<String>,
    val fromIndex: Int,
    val targetIndex: Int = fromIndex,
    val offset: Float = 0f,
    val hasMoved: Boolean = false,
) {
    fun isCompatible(currentIds: List<String>): Boolean =
        fromIndex in quoteIds.indices && quoteIds == currentIds

    /** Used by both pointer movement and auto-scroll so their target-slot calculations agree. */
    fun moveBy(delta: Float, rowHeight: Float): WatchlistDrag {
        if (fromIndex !in quoteIds.indices || rowHeight <= 0f) return this
        val nextOffset = (offset + delta).coerceIn(-fromIndex * rowHeight, (quoteIds.lastIndex - fromIndex) * rowHeight)
        val raw = fromIndex + nextOffset / rowHeight
        var nextTarget = targetIndex.coerceIn(quoteIds.indices)
        while (nextTarget < quoteIds.lastIndex && raw >= nextTarget + DRAG_HYSTERESIS) nextTarget++
        while (nextTarget > 0 && raw <= nextTarget - DRAG_HYSTERESIS) nextTarget--
        // Movement can be clamped at the first/last slot while the pointer still enters an edge band.
        return copy(targetIndex = nextTarget, offset = nextOffset, hasMoved = hasMoved || delta != 0f)
    }

    fun reorderedIds(): List<String> = moveItem(quoteIds, fromIndex, targetIndex)
}

private const val DRAG_HYSTERESIS = 0.6f
