package com.yoke.gainful.designsystem.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.yoke.gainful.designsystem.interaction.GainfulInteractionTokens

private const val MOVE_DAMPING = 0.80f

private const val MOVE_STIFFNESS = 420f

/**
 * Navigation motion tokens.
 *
 * The springs keep the values the design prototype integrates per frame (stiffness `k`, damping
 * `c`); Compose takes the same pair as `stiffness = k` and `dampingRatio = c / 2√k`.
 */
object NavMotion {
    /** Lets the pill start travelling before the icon reacts. */
    const val ENTER_DELAY_MS = 20L

    /** Compatibility alias for the shared navigation press scale. */
    const val PRESS_SCALE = GainfulInteractionTokens.NAV_PRESS_SCALE

    /** Pill travel and the rail indicator. Settles in ~280ms. */
    val Move: AnimationSpec<Float> = spring(dampingRatio = MOVE_DAMPING, stiffness = MOVE_STIFFNESS)

    /** Width changes for the collapsible desktop sidebar. */
    val MoveDp: AnimationSpec<Dp> = spring(dampingRatio = MOVE_DAMPING, stiffness = MOVE_STIFFNESS)

    /** Same spring for the bottom bar slide in/out. */
    internal val MoveOffset: FiniteAnimationSpec<IntOffset> =
        spring(dampingRatio = MOVE_DAMPING, stiffness = MOVE_STIFFNESS)

    /** Icon switching to its selected form. Settles in ~260ms. */
    val Enter: AnimationSpec<Float> = spring(dampingRatio = 0.69f, stiffness = 300f)

    /** Icon leaving the selected form — stiffer so it clears out of the way. ~180ms. */
    val Exit: AnimationSpec<Float> = spring(dampingRatio = 0.88f, stiffness = 520f)

    /** Compatibility alias for the shared press-scale spring. */
    val Press: AnimationSpec<Float> = GainfulInteractionTokens.PressScale

    val LabelColor: AnimationSpec<Color> = tween(durationMillis = 160)

    /** `easeOutBack`: the star fill overshoots ~8% before it settles. */
    val Overshoot = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
}
