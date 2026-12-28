package com.yoke.gainful.designsystem.interaction

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Click target with a quiet state layer and a keyboard-only focus ring.
 *
 * [shape] is used for the feedback only; callers remain responsible for clipping their own content.
 * Pass the control's content color as [stateLayerColor] for filled surfaces so the press layer
 * darkens instead of lightens.
 */
@Composable
fun Modifier.gainfulClickable(
    shape: Shape,
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    stateLayerColor: Color = MaterialTheme.colorScheme.onSurface,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier {
    val source = rememberInteractionSource(interactionSource)
    val indication = rememberGainfulIndication(shape = shape, stateLayerColor = stateLayerColor)
    return gainfulFocusRestoration(indication.desktopFocused).clickable(
        interactionSource = source,
        indication = indication,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onClick = onClick,
    )
}

/**
 * Click target for a full-bleed list row.
 *
 * The state layer fills the row and relies on the parent for clipping, while the keyboard focus
 * ring is inset and rounded so rounded containers and scroll viewports cannot clip it. Keep at
 * least 6dp of content padding so the ring does not overlap the row content.
 */
@Composable
fun Modifier.gainfulListRowClickable(
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    stateLayerColor: Color = MaterialTheme.colorScheme.onSurface,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier {
    val source = rememberInteractionSource(interactionSource)
    val indication =
        rememberGainfulIndication(
            shape = RectangleShape,
            stateLayerColor = stateLayerColor,
            focusRingShape = MaterialTheme.shapes.medium,
            focusRingInset = GainfulInteractionTokens.ListRowFocusRingInset,
        )
    return gainfulFocusRestoration(indication.desktopFocused).clickable(
        interactionSource = source,
        indication = indication,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onClick = onClick,
    )
}

/** Selectable control with the shared state layer and keyboard focus ring. */
@Composable
fun Modifier.gainfulSelectable(
    selected: Boolean,
    shape: Shape,
    enabled: Boolean = true,
    role: Role? = null,
    stateLayerColor: Color = MaterialTheme.colorScheme.onSurface,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier {
    val source = rememberInteractionSource(interactionSource)
    val indication = rememberGainfulIndication(shape = shape, stateLayerColor = stateLayerColor)
    return gainfulFocusRestoration(indication.desktopFocused).selectable(
        selected = selected,
        interactionSource = source,
        indication = indication,
        enabled = enabled,
        role = role,
        onClick = onClick,
    )
}

/** Toggleable control with the shared state layer and keyboard focus ring. */
@Composable
fun Modifier.gainfulToggleable(
    value: Boolean,
    shape: Shape,
    enabled: Boolean = true,
    role: Role? = null,
    stateLayerColor: Color = MaterialTheme.colorScheme.onSurface,
    interactionSource: MutableInteractionSource? = null,
    onValueChange: (Boolean) -> Unit,
): Modifier {
    val source = rememberInteractionSource(interactionSource)
    val indication = rememberGainfulIndication(shape = shape, stateLayerColor = stateLayerColor)
    return gainfulFocusRestoration(indication.desktopFocused).toggleable(
        value = value,
        interactionSource = source,
        indication = indication,
        enabled = enabled,
        role = role,
        onValueChange = onValueChange,
    )
}

/** Clickable surface that also supports a long press, with the shared feedback. */
@Composable
fun Modifier.gainfulCombinedClickable(
    shape: Shape,
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    stateLayerColor: Color = MaterialTheme.colorScheme.onSurface,
    interactionSource: MutableInteractionSource? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val source = rememberInteractionSource(interactionSource)
    val indication = rememberGainfulIndication(shape = shape, stateLayerColor = stateLayerColor)
    return gainfulFocusRestoration(indication.desktopFocused).combinedClickable(
        interactionSource = source,
        indication = indication,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onLongClickLabel = onLongClickLabel,
        onLongClick = onLongClick,
        onClick = onClick,
    )
}

/**
 * Applies the navigation press scale.
 *
 * Apply this before the visual root's clip, background, and border so the whole surface scales.
 * The same [interactionSource] must be passed to the matching clickable modifier.
 */
@Composable
fun Modifier.gainfulPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float,
    enabled: Boolean = true,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by
        animateFloatAsState(
            targetValue = if (pressed && enabled) pressedScale else 1f,
            animationSpec = GainfulInteractionTokens.PressScale,
            label = "gainfulPressScale",
        )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Silent click target for scrims and click-absorbing surfaces; intentionally has no indication. */
@Composable
fun Modifier.gainfulScrimClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    return clickable(
        interactionSource = source,
        indication = null,
        enabled = enabled,
        onClickLabel = onClickLabel,
        onClick = onClick,
    )
}

@Composable
private fun rememberInteractionSource(
    interactionSource: MutableInteractionSource?,
): MutableInteractionSource =
    remember(interactionSource) {
        interactionSource ?: MutableInteractionSource()
    }

@Composable
private fun rememberGainfulIndication(
    shape: Shape,
    stateLayerColor: Color,
    focusRingShape: Shape = shape,
    focusRingInset: Dp = 0.dp,
): GainfulIndication {
    val inputModeManager = LocalInputModeManager.current
    val windowInfo = LocalWindowInfo.current
    val restoration = LocalGainfulFocusRestoration.current
    val desktopFocused = remember(restoration) { restoration?.let { mutableStateOf(false) } }
    val keyboardInput =
        remember(inputModeManager, windowInfo, restoration) {
            derivedStateOf {
                inputModeManager.inputMode == InputMode.Keyboard || restoration?.keepsKeyboardRingFor(windowInfo) == true
            }
        }
    val windowFocused =
        remember(windowInfo) {
            derivedStateOf { windowInfo.isWindowFocused }
        }
    val focusRingColor = MaterialTheme.colorScheme.primary
    val focusRingGapColor = MaterialTheme.colorScheme.background
    return remember(
        shape,
        stateLayerColor,
        focusRingShape,
        focusRingInset,
        keyboardInput,
        desktopFocused,
        windowFocused,
        focusRingColor,
        focusRingGapColor,
    ) {
        GainfulIndication(
            shape = shape,
            stateLayerColor = stateLayerColor,
            focusRingColor = focusRingColor,
            focusRingGapColor = focusRingGapColor,
            showFocusRing = keyboardInput,
            desktopFocused = desktopFocused,
            windowFocused = windowFocused,
            focusRingShape = focusRingShape,
            focusRingInset = focusRingInset,
        )
    }
}

/**
 * Reports focus changes to the nearest [GainfulFocusRestorationHost] so the control can regain
 * keyboard focus after the window is reactivated.
 */
@Composable
private fun Modifier.gainfulFocusRestoration(desktopFocused: MutableState<Boolean>?): Modifier {
    val restoration = LocalGainfulFocusRestoration.current ?: return this
    val windowInfo = LocalWindowInfo.current
    val requester = remember { FocusRequester() }
    DisposableEffect(restoration, requester) {
        onDispose { restoration.onFocusExit(requester) }
    }
    return focusRequester(requester).onFocusChanged { state ->
        desktopFocused?.value = state.isFocused
        if (state.isFocused) {
            restoration.onFocusEnter(requester, windowInfo) { requester.requestFocus() }
        } else {
            restoration.onFocusExit(requester, retainForReactivation = !windowInfo.isWindowFocused)
        }
    }
}
