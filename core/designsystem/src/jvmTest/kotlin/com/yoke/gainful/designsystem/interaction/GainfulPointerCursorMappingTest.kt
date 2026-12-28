package com.yoke.gainful.designsystem.interaction

import java.awt.Cursor
import kotlin.test.Test
import kotlin.test.assertEquals

class GainfulPointerCursorMappingTest {
    @Test
    fun semanticCursorsMapToAwtTypes() {
        assertEquals(Cursor.DEFAULT_CURSOR, GainfulPointerCursor.Default.awtCursorType())
        assertEquals(Cursor.HAND_CURSOR, GainfulPointerCursor.DragIdle.awtCursorType())
        assertEquals(Cursor.MOVE_CURSOR, GainfulPointerCursor.DragActive.awtCursorType())
        assertEquals(Cursor.E_RESIZE_CURSOR, GainfulPointerCursor.HorizontalResize.awtCursorType())
        assertEquals(Cursor.HAND_CURSOR, GainfulPointerCursor.Hand.awtCursorType())
        assertEquals(Cursor.CROSSHAIR_CURSOR, GainfulPointerCursor.Crosshair.awtCursorType())
    }
}
