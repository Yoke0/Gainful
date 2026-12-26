package com.yoke.gainful.navigation

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SidebarResizeStateTest {
    @Test
    fun startsAtTheDefaultExpandedWidth() {
        val state = SidebarResizeState()

        assertEquals(248.dp, state.targetWidth)
        assertEquals(248.dp, state.expandedWidth)
        assertTrue(state.isExpanded)
        assertFalse(state.collapsed)
    }

    @Test
    fun expandedDragClampsAndCommitsTheWidth() {
        val state = SidebarResizeState()
        state.startDrag(state.targetWidth)
        state.dragBy(200.dp)

        assertEquals(320.dp, state.targetWidth)
        state.endDrag()
        assertEquals(320.dp, state.expandedWidth)
        assertFalse(state.dragging)
    }

    @Test
    fun expandedDragCannotGoBelowTheMinimum() {
        val state = SidebarResizeState()
        state.startDrag(state.targetWidth)
        state.dragBy(-500.dp)

        assertEquals(180.dp, state.targetWidth)
        state.endDrag()
        assertEquals(180.dp, state.expandedWidth)
    }

    @Test
    fun collapseAndExpandKeepTheLastExpandedWidth() {
        val state = SidebarResizeState()
        state.startDrag(state.targetWidth)
        state.dragBy(50.dp)
        state.endDrag()

        state.collapse()
        assertEquals(80.dp, state.targetWidth)
        assertFalse(state.isExpanded)

        state.expand()
        assertEquals(298.dp, state.targetWidth)
        assertTrue(state.isExpanded)
    }

    @Test
    fun collapsedDragBelowTheMinimumSnapsBack() {
        val state = SidebarResizeState()
        state.collapse()
        state.startDrag(state.targetWidth)
        state.dragBy(90.dp)

        assertEquals(170.dp, state.targetWidth)
        assertFalse(state.isExpanded)
        state.endDrag()
        assertEquals(80.dp, state.targetWidth)
        assertTrue(state.collapsed)
        assertEquals(248.dp, state.expandedWidth)
    }

    @Test
    fun collapsedDragAtTheMinimumCommitsAnExpandedWidth() {
        val state = SidebarResizeState()
        state.collapse()
        state.startDrag(state.targetWidth)
        state.dragBy(100.dp)

        assertEquals(180.dp, state.targetWidth)
        assertTrue(state.isExpanded)
        state.endDrag()
        assertFalse(state.collapsed)
        assertEquals(180.dp, state.expandedWidth)
        assertEquals(180.dp, state.targetWidth)
    }

    @Test
    fun cancelDragRestoresThePreviousState() {
        val state = SidebarResizeState()
        state.startDrag(state.targetWidth)
        state.dragBy(50.dp)
        state.cancelDrag()

        assertEquals(248.dp, state.targetWidth)
        assertFalse(state.dragging)
        assertTrue(state.isExpanded)
    }
}
