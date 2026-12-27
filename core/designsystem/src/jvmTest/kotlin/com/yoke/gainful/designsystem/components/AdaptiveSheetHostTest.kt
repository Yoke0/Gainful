package com.yoke.gainful.designsystem.components

import androidx.window.core.layout.WindowSizeClass
import kotlin.test.Test
import kotlin.test.assertEquals

class AdaptiveSheetHostTest {
    @Test
    fun compactAndMediumWidthsKeepTheBottomSheet() {
        assertEquals(SheetHost.BottomSheet, sheetHostFor(WindowSizeClass(0, 700)))
        assertEquals(
            SheetHost.BottomSheet,
            sheetHostFor(WindowSizeClass(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND, 700)),
        )
        assertEquals(
            SheetHost.BottomSheet,
            sheetHostFor(WindowSizeClass(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND - 1, 700)),
        )
    }

    @Test
    fun expandedWidthUsesTheSideSheet() {
        assertEquals(
            SheetHost.SideSheet,
            sheetHostFor(WindowSizeClass(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND, 700)),
        )
        assertEquals(
            SheetHost.SideSheet,
            sheetHostFor(WindowSizeClass(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND, 700)),
        )
    }
}
