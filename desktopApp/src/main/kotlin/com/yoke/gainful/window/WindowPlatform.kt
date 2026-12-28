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
     * Whether the platform hides native decorations so the app shell can draw its own title bar.
     * When true, [titleBarHeight] describes the app-drawn title bar.
     */
    val customTitleBar: Boolean get() = false

    /**
     * Height of native chrome that overlaps Compose content, or of the app-drawn title bar when
     * [customTitleBar] is true. Most platforms keep content below the native title bar, so this
     * is zero unless the platform opts into overlay or custom chrome.
     */
    fun titleBarHeight(placement: WindowPlacement): Dp = 0.dp

    /** Applies native window properties before the first frame. */
    fun configure(window: ComposeWindow) = Unit

    /** Prepares native bounds before the host transitions from floating to maximized. */
    fun prepareMaximize(window: ComposeWindow) = Unit

    /** Applies the platform window outline for the current placement. */
    fun applyWindowShape(
        window: ComposeWindow,
        placement: WindowPlacement,
    ) = Unit

    /** Removes any custom window outline. */
    fun clearWindowShape(window: ComposeWindow) = Unit

    /**
     * Installs native listeners and returns a cleanup function that removes them.
     * Default platforms rely on their native title bar and need no extra hooks.
     */
    fun installHooks(
        window: ComposeWindow,
        state: WindowState,
        onToggleMaximized: () -> Unit,
        sidebarWidth: () -> Dp = { 0.dp },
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
