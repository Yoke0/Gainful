package com.yoke.gainful.designsystem.interaction

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Shared state-layer, focus-ring, and press-scale values for interactive surfaces. */
object GainfulInteractionTokens {
    const val HOVER_ALPHA = 0.05f

    const val PRESS_ALPHA = 0.10f

    const val FOCUS_ALPHA = 0.05f

    val FocusRingWidth: Dp = 2.dp

    val FocusRingGap: Dp = 2.dp

    const val NAV_PRESS_SCALE = 0.93f

    const val CARD_PRESS_SCALE = 0.99f

    val PressIn: FiniteAnimationSpec<Float> =
        tween(durationMillis = 90, easing = LinearOutSlowInEasing)

    val PressOut: FiniteAnimationSpec<Float> =
        tween(durationMillis = 160, easing = FastOutSlowInEasing)

    val Hover: FiniteAnimationSpec<Float> =
        tween(durationMillis = 120, easing = LinearOutSlowInEasing)

    val Focus: FiniteAnimationSpec<Float> =
        tween(durationMillis = 120, easing = LinearOutSlowInEasing)

    /** Press scale spring shared with navigation motion. */
    val PressScale: AnimationSpec<Float> =
        spring(dampingRatio = 0.79f, stiffness = 700f)
}
