package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.RichTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TooltipState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.ic_info
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

/**
 * Preferred placement of a Gainful tooltip relative to its anchor.
 *
 * The wrapper maps this to Material 3's [TooltipAnchorPosition], keeping the experimental
 * Material 3 type out of feature modules.
 */
enum class GainfulTooltipPlacement {
    Above,
    Below,
    Start,
    End,
}

/**
 * A brief Material 3 plain tooltip for an icon-only control.
 *
 * Use this when the anchor has no visible text. Do not repeat an already visible label, and keep
 * critical information out of tooltips. Hover, keyboard focus and long press are handled by
 * Material 3's [TooltipBox]; the tooltip dismisses when the app window loses focus.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GainfulPlainTooltip(
    text: String,
    modifier: Modifier = Modifier,
    placement: GainfulTooltipPlacement = GainfulTooltipPlacement.Above,
    content: @Composable () -> Unit,
) {
    WindowAwareTooltipAnchor(modifier) { state ->
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(placement.toMaterial()),
            tooltip = { PlainTooltip { Text(text) } },
            state = state,
            content = content,
        )
    }
}

/**
 * A persistent Material 3 rich tooltip for definitions, scope differences or a follow-up action.
 *
 * The tooltip stays visible while hovered or focused and is dismissed by Escape, an outside tap or
 * its action, or when the app window loses focus. The Gainful theme raises the container to
 * surfaceContainerHigh with a neutral border so it separates from cards without adding decorative
 * accents. Use [GainfulInfoTooltip] when the tooltip needs an explicit info-icon affordance.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GainfulRichTooltip(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    placement: GainfulTooltipPlacement = GainfulTooltipPlacement.Above,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    WindowAwareTooltipAnchor(modifier, isPersistent = true) { state ->
        GainfulRichTooltipBox(
            title = title,
            body = body,
            state = state,
            placement = placement,
            actionLabel = actionLabel,
            onAction = onAction,
            content = content,
        )
    }
}

/**
 * An info-icon anchor with a persistent Material 3 rich tooltip.
 *
 * Hover, focus and long press follow Material 3. Tapping the info icon also opens the tooltip,
 * which is useful for touch users who expect an explicit info affordance to be tappable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GainfulInfoTooltip(
    contentDescription: String,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    placement: GainfulTooltipPlacement = GainfulTooltipPlacement.Below,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()

    WindowAwareTooltipAnchor(modifier, isPersistent = true) { state ->
        GainfulRichTooltipBox(
            title = title,
            body = body,
            state = state,
            placement = placement,
            actionLabel = actionLabel,
            onAction = onAction,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .gainfulClickable(shape = CircleShape, role = Role.Button) {
                            if (!state.isVisible) {
                                scope.launch { state.show() }
                            }
                        }
                        .semantics { this.contentDescription = contentDescription },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_info),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GainfulRichTooltipBox(
    title: String,
    body: String,
    state: TooltipState,
    placement: GainfulTooltipPlacement,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val hasAction = actionLabel != null && onAction != null

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(placement.toMaterial()),
        state = state,
        hasAction = hasAction,
        tooltip = {
            Box {
                RichTooltip(
                    colors =
                        TooltipDefaults.richTooltipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            actionContentColor = MaterialTheme.colorScheme.primary,
                        ),
                    title = { Text(title) },
                    action =
                        if (hasAction) {
                            {
                                GainfulTextButton(
                                    label = actionLabel.orEmpty(),
                                    contentPadding = PaddingValues(0.dp),
                                    onClick = {
                                        onAction()
                                        state.dismiss()
                                    },
                                )
                            }
                        } else {
                            null
                        },
                ) {
                    Text(body)
                }
                Box(
                    modifier =
                        Modifier
                            .matchParentSize()
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                                shape = TooltipDefaults.richTooltipContainerShape,
                            ),
                )
            }
        },
        content = content,
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun WindowAwareTooltipAnchor(
    modifier: Modifier,
    isPersistent: Boolean = false,
    content: @Composable (TooltipState) -> Unit,
) {
    val state = rememberTooltipState(isPersistent = isPersistent)
    val window = LocalWindowInfo.current
    // Keep Material's pointer handler mounted. Reattaching it turns the next in-bounds
    // mouse move into a new Enter even if the pointer never left the anchor.
    val gated =
        remember(window, state) {
            object : TooltipState by state {
                override suspend fun show(mutatePriority: MutatePriority) {
                    if (window.isWindowFocused) state.show(mutatePriority)
                }
            }
        }
    var anchorFocused by remember { mutableStateOf(false) }
    var wasInactive by remember(window) { mutableStateOf(false) }
    val windowFocused = window.isWindowFocused
    LaunchedEffect(gated, windowFocused) {
        if (!windowFocused) {
            wasInactive = true
            state.dismiss()
        } else if (wasInactive) {
            wasInactive = false
            if (anchorFocused) gated.show(MutatePriority.PreventUserInput)
        }
    }
    Box(modifier = modifier.onFocusChanged { anchorFocused = it.isFocused }) { content(gated) }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun GainfulTooltipPlacement.toMaterial(): TooltipAnchorPosition =
    when (this) {
        GainfulTooltipPlacement.Above -> TooltipAnchorPosition.Above
        GainfulTooltipPlacement.Below -> TooltipAnchorPosition.Below
        GainfulTooltipPlacement.Start -> TooltipAnchorPosition.Start
        GainfulTooltipPlacement.End -> TooltipAnchorPosition.End
    }
