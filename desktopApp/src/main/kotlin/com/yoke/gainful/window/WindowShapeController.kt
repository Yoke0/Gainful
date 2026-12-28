package com.yoke.gainful.window

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.window.WindowPlacement

/**
 * Applies the platform-specific window outline. Windows 11 uses DWM native rounding; other
 * platforms keep their native window shape.
 */
internal class WindowShapeController(
    private val window: ComposeWindow,
    private val platform: WindowPlatform,
) {
    fun install(initialPlacement: WindowPlacement) {
        platform.applyWindowShape(window, initialPlacement)
    }

    fun update(placement: WindowPlacement) {
        platform.applyWindowShape(window, placement)
    }

    fun dispose() {
        platform.clearWindowShape(window)
    }
}
