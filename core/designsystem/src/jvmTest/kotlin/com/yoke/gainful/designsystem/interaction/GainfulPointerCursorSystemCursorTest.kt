package com.yoke.gainful.designsystem.interaction

import java.awt.GraphicsEnvironment
import java.awt.image.BaseMultiResolutionImage
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GainfulPointerCursorSystemCursorTest {
    @Test
    fun macOsDragCursorsUseSystemHandCursors() {
        if (!System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)) return
        if (GraphicsEnvironment.isHeadless()) return

        assertTrue(
            GainfulPointerCursor.DragIdle.pointerIcon().toString().contains("openHandCursor"),
            "DragIdle should use the macOS open hand cursor",
        )
        assertTrue(
            GainfulPointerCursor.DragActive.pointerIcon().toString().contains("closedHandCursor"),
            "DragActive should use the macOS closed hand cursor",
        )
    }

    @Test
    fun retinaCursorImageKeepsPointSize() {
        val image = BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB).toCursorImage()

        assertTrue(image is BaseMultiResolutionImage)
        assertEquals(32, image.getWidth(null))
        assertEquals(32, image.getHeight(null))
    }

    @Test
    fun smallCursorImageIsNotRescaled() {
        val source = BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB)
        val image = source.toCursorImage()

        assertSame(source, image)
        assertEquals(32, image.getWidth(null))
    }
}
