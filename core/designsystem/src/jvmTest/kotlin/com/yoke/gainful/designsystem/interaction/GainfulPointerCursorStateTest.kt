package com.yoke.gainful.designsystem.interaction

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GainfulPointerCursorStateTest {
    @Test
    fun emptyStateHasNoCursor() {
        assertNull(GainfulPointerCursorState().cursor)
    }

    @Test
    fun latestOwnerWinsAndReleasingRestoresPrevious() {
        val state = GainfulPointerCursorState()
        val first = Any()
        val second = Any()

        state.show(first, GainfulPointerCursor.Hand)
        assertEquals(GainfulPointerCursor.Hand, state.cursor)

        state.show(second, GainfulPointerCursor.DragActive)
        assertEquals(GainfulPointerCursor.DragActive, state.cursor)

        state.clear(second)
        assertEquals(GainfulPointerCursor.Hand, state.cursor)

        state.clear(first)
        assertNull(state.cursor)
    }

    @Test
    fun clearingAnotherOwnerKeepsTheActiveCursor() {
        val state = GainfulPointerCursorState()
        val owner = Any()
        state.show(owner, GainfulPointerCursor.HorizontalResize)

        state.clear(Any())

        assertEquals(GainfulPointerCursor.HorizontalResize, state.cursor)
    }

    @Test
    fun showingSameOwnerUpdatesCursorAndOrder() {
        val state = GainfulPointerCursorState()
        val first = Any()
        val second = Any()

        state.show(first, GainfulPointerCursor.Hand)
        state.show(second, GainfulPointerCursor.Crosshair)
        state.show(first, GainfulPointerCursor.DragIdle)

        assertEquals(GainfulPointerCursor.DragIdle, state.cursor)
        state.clear(first)
        assertEquals(GainfulPointerCursor.Crosshair, state.cursor)
    }

    @Test
    fun gesturePriorityWinsOverHoverRegardlessOfOrder() {
        val state = GainfulPointerCursorState()
        val hover = Any()
        val gesture = Any()

        state.show(hover, GainfulPointerCursor.HorizontalResize, GainfulPointerCursorPriority.Hover)
        state.show(gesture, GainfulPointerCursor.DragActive)
        assertEquals(GainfulPointerCursor.DragActive, state.cursor)

        state.clear(gesture)
        assertEquals(GainfulPointerCursor.HorizontalResize, state.cursor)

        state.show(gesture, GainfulPointerCursor.DragActive)
        state.clear(hover)
        assertEquals(GainfulPointerCursor.DragActive, state.cursor)
    }
}
