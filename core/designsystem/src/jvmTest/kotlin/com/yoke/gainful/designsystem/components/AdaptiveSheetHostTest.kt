package com.yoke.gainful.designsystem.components

import androidx.window.core.layout.WindowSizeClass
import kotlin.test.Test
import kotlin.test.assertEquals

class AdaptiveSheetHostTest {
    @Test
    fun widthsBelowExpandedKeepTheBottomSheet() {
        assertEquals(SheetHost.BottomSheet, sheetHostFor(WindowSizeClass(839, 700)))
    }

    @Test
    fun expandedWidthUsesTheCenteredDialog() {
        assertEquals(SheetHost.CenteredDialog, sheetHostFor(WindowSizeClass(840, 700)))
    }
}
