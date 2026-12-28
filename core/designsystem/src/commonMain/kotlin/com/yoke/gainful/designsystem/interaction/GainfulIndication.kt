package com.yoke.gainful.designsystem.interaction

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal class GainfulIndication(
    private val shape: Shape,
    private val stateLayerColor: Color,
    private val focusRingColor: Color,
    private val focusRingGapColor: Color,
    private val showFocusRing: State<Boolean>,
    private val windowFocused: State<Boolean>,
    val desktopFocused: MutableState<Boolean>? = null,
    private val focusRingShape: Shape = shape,
    private val focusRingInset: Dp = 0.dp,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        GainfulIndicationNode(
            interactionSource = interactionSource,
            shape = shape,
            stateLayerColor = stateLayerColor,
            focusRingColor = focusRingColor,
            focusRingGapColor = focusRingGapColor,
            showFocusRing = showFocusRing,
            windowFocused = windowFocused,
            desktopFocused = desktopFocused,
            focusRingShape = focusRingShape,
            focusRingInset = focusRingInset,
        )

    override fun equals(other: Any?): Boolean =
        other is GainfulIndication &&
            shape == other.shape &&
            stateLayerColor == other.stateLayerColor &&
            focusRingColor == other.focusRingColor &&
            focusRingGapColor == other.focusRingGapColor &&
            showFocusRing == other.showFocusRing &&
            windowFocused == other.windowFocused &&
            desktopFocused == other.desktopFocused &&
            focusRingShape == other.focusRingShape &&
            focusRingInset == other.focusRingInset

    override fun hashCode(): Int {
        var result = shape.hashCode()
        result = 31 * result + stateLayerColor.hashCode()
        result = 31 * result + focusRingColor.hashCode()
        result = 31 * result + focusRingGapColor.hashCode()
        result = 31 * result + showFocusRing.hashCode()
        result = 31 * result + windowFocused.hashCode()
        result = 31 * result + desktopFocused.hashCode()
        result = 31 * result + focusRingShape.hashCode()
        result = 31 * result + focusRingInset.hashCode()
        return result
    }
}

private class GainfulIndicationNode(
    private val interactionSource: InteractionSource,
    private val shape: Shape,
    private val stateLayerColor: Color,
    private val focusRingColor: Color,
    private val focusRingGapColor: Color,
    private val showFocusRing: State<Boolean>,
    private val windowFocused: State<Boolean>,
    private val desktopFocused: State<Boolean>?,
    private val focusRingShape: Shape,
    private val focusRingInset: Dp,
) : Modifier.Node(),
    DrawModifierNode {
    private val activePresses = mutableSetOf<PressInteraction.Press>()
    private val activeHovers = mutableSetOf<HoverInteraction.Enter>()
    private val activeFocuses = mutableSetOf<FocusInteraction.Focus>()
    private val animatedAlpha = Animatable(0f)
    private var lastTargetAlpha = 0f
    private var alphaAnimationJob: Job? = null
    private var isFocusRingVisible by mutableStateOf(false)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> activePresses += interaction
                    is PressInteraction.Release -> activePresses -= interaction.press
                    is PressInteraction.Cancel -> activePresses -= interaction.press
                    is HoverInteraction.Enter -> activeHovers += interaction
                    is HoverInteraction.Exit -> activeHovers -= interaction.enter
                    is FocusInteraction.Focus -> activeFocuses += interaction
                    is FocusInteraction.Unfocus -> activeFocuses -= interaction.focus
                    else -> return@collect
                }
                updateTarget()
            }
        }
        coroutineScope.launch {
            snapshotFlow { Triple(showFocusRing.value, windowFocused.value, desktopFocused?.value) }
                .distinctUntilChanged()
                .collect { updateTarget() }
        }
    }

    override fun onDetach() {
        alphaAnimationJob?.cancel()
        alphaAnimationJob = null
    }

    override fun ContentDrawScope.draw() {
        drawContent()

        val alpha = animatedAlpha.value
        if (alpha > 0f) {
            drawOutline(
                outline = shape.createOutline(size, layoutDirection, this),
                color = stateLayerColor,
                alpha = alpha,
            )
        }

        if (isFocusRingVisible) {
            drawFocusRing()
        }
    }

    private fun updateTarget() {
        val hovered = activeHovers.isNotEmpty() && windowFocused.value
        val focused = (desktopFocused?.value ?: activeFocuses.isNotEmpty()) && windowFocused.value
        val targetAlpha =
            gainfulStateLayerAlpha(
                pressed = activePresses.isNotEmpty(),
                hovered = hovered,
                focused = focused,
                showFocusRing = showFocusRing.value,
            )
        if (targetAlpha != lastTargetAlpha) {
            lastTargetAlpha = targetAlpha
            alphaAnimationJob?.cancel()
            alphaAnimationJob =
                coroutineScope.launch {
                    animatedAlpha.animateTo(
                        targetValue = targetAlpha,
                        animationSpec = targetAlphaAnimationSpec(targetAlpha),
                    )
                }
        }

        isFocusRingVisible =
            gainfulFocusRingVisible(
                showFocusRing = showFocusRing.value,
                focused = focused,
            )
    }

    private fun targetAlphaAnimationSpec(targetAlpha: Float): AnimationSpec<Float> {
        if (targetAlpha <= animatedAlpha.value) {
            return GainfulInteractionTokens.PressOut
        }
        return if (targetAlpha >= GainfulInteractionTokens.PRESS_ALPHA) {
            GainfulInteractionTokens.PressIn
        } else if (activeFocuses.isNotEmpty() && activeHovers.isEmpty()) {
            GainfulInteractionTokens.Focus
        } else {
            GainfulInteractionTokens.Hover
        }
    }

    private fun DrawScope.drawFocusRing() {
        val ringWidth = GainfulInteractionTokens.FocusRingWidth.toPx()
        val gapWidth = GainfulInteractionTokens.FocusRingGap.toPx()
        val focusInsetPx = focusRingInset.toPx()
        val outerInset = focusInsetPx + ringWidth / 2f
        val gapInset = focusInsetPx + ringWidth + gapWidth / 2f
        val outerSize = Size(size.width - outerInset * 2f, size.height - outerInset * 2f)
        if (outerSize.width <= 0f || outerSize.height <= 0f) return

        val outerOutline = focusRingShape.createOutline(outerSize, layoutDirection, this)
        translate(left = outerInset, top = outerInset) {
            drawOutline(
                outline = outerOutline,
                color = focusRingColor,
                style = Stroke(width = ringWidth),
            )
        }

        val gapSize = Size(size.width - gapInset * 2f, size.height - gapInset * 2f)
        if (gapSize.width <= 0f || gapSize.height <= 0f) return
        val gapOutline = focusRingShape.createOutline(gapSize, layoutDirection, this)
        translate(left = gapInset, top = gapInset) {
            drawOutline(
                outline = gapOutline,
                color = focusRingGapColor,
                style = Stroke(width = gapWidth),
            )
        }
    }
}

internal fun gainfulStateLayerAlpha(
    pressed: Boolean,
    hovered: Boolean,
    focused: Boolean,
    showFocusRing: Boolean,
): Float =
    when {
        pressed -> GainfulInteractionTokens.PRESS_ALPHA
        hovered -> GainfulInteractionTokens.HOVER_ALPHA
        focused && showFocusRing -> GainfulInteractionTokens.FOCUS_ALPHA
        else -> 0f
    }

internal fun gainfulFocusRingVisible(
    showFocusRing: Boolean,
    focused: Boolean,
): Boolean = showFocusRing && focused
