package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TooltipState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
 * Material 3's [TooltipBox].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GainfulPlainTooltip(
    text: String,
    modifier: Modifier = Modifier,
    placement: GainfulTooltipPlacement = GainfulTooltipPlacement.Above,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(placement.toMaterial()),
            tooltip = { PlainTooltip { Text(text) } },
            state = rememberTooltipState(),
            content = content,
        )
    }
}

/**
 * A persistent Material 3 rich tooltip for definitions, scope differences or a follow-up action.
 *
 * The tooltip stays visible while hovered or focused and is dismissed by Escape, an outside tap or
 * its action. The Gainful theme raises the container to surfaceContainerHigh with a neutral border
 * so it separates from cards without adding decorative accents. Use [GainfulInfoTooltip] when the
 * tooltip needs an explicit info-icon affordance.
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
    val state = rememberTooltipState(isPersistent = true)
    Box(modifier = modifier) {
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
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()

    Box(modifier = modifier) {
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
                        .clickable(role = Role.Button) {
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
                                TextButton(
                                    onClick = {
                                        onAction()
                                        state.dismiss()
                                    },
                                    contentPadding = PaddingValues(0.dp),
                                ) {
                                    Text(actionLabel.orEmpty())
                                }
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

@OptIn(ExperimentalMaterial3Api::class)
private fun GainfulTooltipPlacement.toMaterial(): TooltipAnchorPosition =
    when (this) {
        GainfulTooltipPlacement.Above -> TooltipAnchorPosition.Above
        GainfulTooltipPlacement.Below -> TooltipAnchorPosition.Below
        GainfulTooltipPlacement.Start -> TooltipAnchorPosition.Start
        GainfulTooltipPlacement.End -> TooltipAnchorPosition.End
    }
