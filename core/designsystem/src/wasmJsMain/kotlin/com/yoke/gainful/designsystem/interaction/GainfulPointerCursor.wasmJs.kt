package com.yoke.gainful.designsystem.interaction

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon

actual fun Modifier.gainfulPointerCursor(
    cursor: GainfulPointerCursor,
    overrideDescendants: Boolean,
): Modifier =
    pointerHoverIcon(
        icon =
            when (cursor) {
                GainfulPointerCursor.Default,
                GainfulPointerCursor.DragIdle,
                GainfulPointerCursor.DragActive,
                GainfulPointerCursor.HorizontalResize,
                -> PointerIcon.Default

                GainfulPointerCursor.Hand -> PointerIcon.Hand

                GainfulPointerCursor.Crosshair -> PointerIcon.Crosshair
            },
        overrideDescendants = overrideDescendants,
    )
