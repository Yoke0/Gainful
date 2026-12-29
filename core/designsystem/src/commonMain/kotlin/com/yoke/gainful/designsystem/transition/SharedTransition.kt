package com.yoke.gainful.designsystem.transition

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

object GainfulSharedElementMotion {
    const val DURATION_MILLIS = 500

    val Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    val BoundsTransform =
        BoundsTransform { _, _ ->
            tween(
                durationMillis = DURATION_MILLIS,
                easing = Easing,
            )
        }
}

/**
 * Geometry shared by the allocation card and its expanded overlay so label shared elements can
 * be clipped to the card's scrolling viewport while the surface expands.
 */
class SharedLabelOverlayState {
    var viewport: Rect by mutableStateOf(Rect.Zero)
    var fullBounds: Rect by mutableStateOf(Rect.Zero)

    /** Current morph progress; read from the draw phase instead of during composition. */
    var progress: () -> Float = { 0f }
}

val LocalSharedLabelOverlay = staticCompositionLocalOf { SharedLabelOverlayState() }
