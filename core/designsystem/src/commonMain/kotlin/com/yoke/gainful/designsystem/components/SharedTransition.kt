package com.yoke.gainful.designsystem.components

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/**
 * Geometry shared by the allocation card and its full-screen overlay so label shared elements can
 * be clipped to the card's scrolling viewport while the surface expands.
 */
class SharedLabelOverlayState {
    var viewport: Rect by mutableStateOf(Rect.Zero)
    var fullBounds: Rect by mutableStateOf(Rect.Zero)

    /** Current morph progress; read from the draw phase instead of during composition. */
    var progress: () -> Float = { 0f }
}

val LocalSharedLabelOverlay = staticCompositionLocalOf { SharedLabelOverlayState() }
