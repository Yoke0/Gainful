package com.yoke.gainful.window

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.yoke.gainful.common.DesktopOs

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
     * Whether the host window is created without native decorations. Platforms that draw their own
     * title bar normally hide native decorations; a host that keeps native frame styles for system
     * rounding and shadows overrides this to false and installs its own title-bar integration.
     */
    val undecorated: Boolean get() = customTitleBar

    /**
     * Height of native chrome that overlaps Compose content, or of the app-drawn title bar when
     * [customTitleBar] is true. Most platforms keep content below the native title bar, so this
     * is zero unless the platform opts into overlay or custom chrome.
     */
    fun titleBarHeight(placement: WindowPlacement): Dp = 0.dp

    /** Applies native window properties before the first frame. */
    fun configure(window: ComposeWindow) = Unit

    /** Applies host-specific window setup before the native window becomes displayable. */
    fun prepareWindow(window: ComposeWindow) = Unit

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
    os: DesktopOs = DesktopOs.current(),
): WindowPlatform =
    when {
        os.isMacOs -> MacOsPlatform
        os.isWindows -> WindowsPlatform
        os.isLinux -> LinuxPlatform
        else -> OtherPlatform
    }

/**
 * Fallback for desktop OSes without a dedicated implementation; keeps native window behavior.
 */
internal object OtherPlatform : WindowPlatform
