package com.yoke.gainful.app

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Height of the app-drawn desktop title bar. */
val DesktopWindowTitleBarHeight = 36.dp

/**
 * Window actions supplied by a host that draws its own title bar.
 *
 * Platforms that keep native decorations leave this null. Platforms that opt into an app-drawn
 * title bar provide these callbacks so the shared shell can render the window controls.
 */
@Immutable
data class WindowTitleBarActions(
    val onMinimize: () -> Unit,
    val onToggleMaximize: () -> Unit,
    val onClose: () -> Unit,
)

/**
 * Window information the shared app shell needs from its host platform.
 *
 * The desktop entry point provides this local. Mobile keeps the default so its navigation
 * remains unchanged.
 *
 * @property titleBarHeight Height of the native title bar that sidebar headers and overlays must
 * keep clear of, or the height of the app-drawn title bar when [titleBarActions] is non-null.
 * @property titleBarActions Non-null when the host hides native decorations and lets the shell
 * draw its own title bar.
 * @property isMaximized Whether the host window is currently maximized, used to choose the
 * maximize or restore control.
 */
@Immutable
data class AppWindowChrome(
    val isDesktop: Boolean = false,
    val titleBarHeight: Dp = 0.dp,
    val isMaximized: Boolean = false,
    val titleBarActions: WindowTitleBarActions? = null,
)

val LocalAppWindowChrome = staticCompositionLocalOf { AppWindowChrome() }

/**
 * Navigation controls in the app-drawn title bar follow the content's overlay state. The app
 * root owns this state and the navigation shell updates it while a blocking overlay is mounted.
 */
val LocalDesktopTitleBarNavigationEnabled = compositionLocalOf<MutableState<Boolean>?> { null }
