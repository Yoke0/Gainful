package com.yoke.gainful.navigation

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp

/** Sidebar state shared by the app-drawn title bar and the navigation shell. */
internal data class DesktopSidebarLayout(
    val state: SidebarResizeState,
    val width: Dp,
)

internal val LocalDesktopSidebarLayout = compositionLocalOf<DesktopSidebarLayout?> { null }
