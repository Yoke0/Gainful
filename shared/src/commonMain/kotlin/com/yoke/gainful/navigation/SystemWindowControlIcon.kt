package com.yoke.gainful.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal enum class WindowControlIcon {
    Minimize,
    Maximize,
    Restore,
    Close,
}

/**
 * Draws a system-provided window control glyph when the host exposes one.
 *
 * Returns false when no system icon is available so the caller can fall back to the bundled
 * vector icon.
 */
@Composable
internal expect fun SystemWindowControlIcon(
    icon: WindowControlIcon,
    tint: Color,
): Boolean
