package com.yoke.gainful.feature.watchlist.overview.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchlistDragTest {
    private val ids = listOf("a", "b", "c", "d")

    @Test
    fun scrollMovementUpdatesTargetWithoutAnotherPointerEvent() {
        val drag = WatchlistDrag(ids, 0).moveBy(180f, 100f)
        assertEquals(2, drag.targetIndex)
        assertEquals(180f, drag.offset)
        assertEquals(listOf("b", "c", "a", "d"), drag.reorderedIds())
    }

    @Test
    fun upwardScrollUpdatesTargetAndClampsAtFirstRow() {
        val drag = WatchlistDrag(ids, 3).moveBy(-1_000f, 100f)
        assertEquals(0, drag.targetIndex)
        assertEquals(-300f, drag.offset)
        assertEquals(listOf("d", "a", "b", "c"), drag.reorderedIds())
    }

    @Test
    fun hysteresisPreventsMidpointOscillation() {
        val drag = WatchlistDrag(ids, 0).moveBy(61f, 100f)
        assertEquals(1, drag.targetIndex)
        assertEquals(1, drag.moveBy(-12f, 100f).targetIndex)
        assertEquals(0, drag.moveBy(-22f, 100f).targetIndex)
    }

    @Test
    fun movementIsTrackedEvenWhenOffsetIsClampedOrReturnsToZero() {
        val first = WatchlistDrag(ids, 0)
        assertFalse(first.hasMoved)
        assertFalse(first.moveBy(0f, 100f).hasMoved)
        val aboveFirst = first.moveBy(-10f, 100f)
        assertEquals(0f, aboveFirst.offset)
        assertTrue(aboveFirst.hasMoved)
        val belowLast = WatchlistDrag(ids, ids.lastIndex).moveBy(10f, 100f)
        assertEquals(0f, belowLast.offset)
        assertTrue(belowLast.hasMoved)
        val returned = first.moveBy(50f, 100f).moveBy(-50f, 100f)
        assertEquals(0f, returned.offset)
        assertTrue(returned.hasMoved)
    }

    @Test
    fun incomingOrderChangesInvalidateCapturedIndicesEvenWithSameMembers() {
        val drag = WatchlistDrag(ids, 1)
        assertTrue(drag.isCompatible(ids.toList()))
        assertFalse(drag.isCompatible(listOf("b", "a", "c", "d")))
        assertFalse(drag.isCompatible(ids.drop(1)))
        assertFalse(drag.isCompatible(ids + "e"))
    }

    @Test
    fun nextDragUsesTheNewSlotIdentity() {
        val reordered = WatchlistDrag(ids, 0).moveBy(180f, 100f).reorderedIds()
        val next = WatchlistDrag(reordered, 0).moveBy(180f, 100f)
        assertEquals(listOf("c", "a", "b", "d"), next.reorderedIds())
    }

    @Test
    fun invalidDragAndZeroHeightAreNoOps() {
        val invalid = WatchlistDrag(ids, -1)
        assertFalse(invalid.isCompatible(ids))
        assertEquals(invalid, invalid.moveBy(50f, 100f))
        assertEquals(ids, invalid.reorderedIds())
        val drag = WatchlistDrag(ids, 0)
        assertEquals(drag, drag.moveBy(50f, 0f))
    }
}
