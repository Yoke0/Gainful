package com.yoke.gainful.window

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState

/**
 * Host-specific window chrome and native window behavior.
 *
 * Common window state, sizing, and content live outside this abstraction. Each supported OS has
 * its own implementation so future platform-specific behavior can be added without branching in
 * the entry point.
 */
internal interface WindowPlatform {
    /**
     * Height of native chrome that overlaps Compose content. Most platforms keep content below
     * the native title bar, so this is zero unless the platform opts into overlay chrome.
     */
    fun titleBarHeight(placement: WindowPlacement): Dp = 0.dp

    /** Applies native window properties before the first frame. */
    fun configure(window: ComposeWindow) = Unit

    /**
     * Installs native listeners and returns a cleanup function that removes them.
     * Default platforms rely on their native title bar and need no extra hooks.
     */
    fun installHooks(
        window: ComposeWindow,
        state: WindowState,
        onToggleMaximized: () -> Unit,
    ): () -> Unit = {}
}

internal fun detectWindowPlatform(
    osName: String = System.getProperty("os.name").orEmpty(),
): WindowPlatform =
    when {
        osName.startsWith("Mac", ignoreCase = true) ||
            osName.startsWith("Darwin", ignoreCase = true) -> MacOsPlatform

        osName.startsWith("Windows", ignoreCase = true) -> WindowsPlatform

        osName.contains("Linux", ignoreCase = true) -> LinuxPlatform

        else -> OtherPlatform
    }

/**
 * Fallback for desktop OSes without a dedicated implementation; keeps native window behavior.
 */
internal object OtherPlatform : WindowPlatform
