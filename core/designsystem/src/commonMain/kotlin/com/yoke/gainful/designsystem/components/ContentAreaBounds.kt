package com.yoke.gainful.designsystem.components

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf

/** Bounds of the app's main content area in root coordinates, in pixels. */
@Immutable
data class ContentAreaBounds(
    val leftPx: Int,
    val topPx: Int,
    val widthPx: Int,
    val heightPx: Int,
)

val LocalContentAreaBounds = compositionLocalOf<ContentAreaBounds?> { null }

/** True when the app is running in the desktop shell with its persistent sidebar. */
val LocalIsDesktopPlatform = staticCompositionLocalOf { false }
