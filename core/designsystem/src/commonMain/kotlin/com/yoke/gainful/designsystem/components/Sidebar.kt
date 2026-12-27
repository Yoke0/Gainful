package com.yoke.gainful.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Width of the persistent desktop navigation sidebar. */
val SidebarWidth = 248.dp

/** Width of the sidebar when only avatars and icons are shown. */
val SidebarCollapsedWidth = 80.dp

/** Minimum width of the expanded desktop sidebar. */
val SidebarMinWidth = 180.dp

/** Maximum width of the expanded desktop sidebar. */
val SidebarMaxWidth = 320.dp

@Composable
fun SidebarItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showLabel: Boolean = true,
    icon: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val containerColor by animateColorAsState(
        targetValue =
            when {
                selected -> MaterialTheme.colorScheme.primaryContainer
                hovered && enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                else -> Color.Transparent
            },
        animationSpec = NavMotion.LabelColor,
        label = "sidebarItemContainer",
    )
    val contentColor by animateColorAsState(
        targetValue =
            if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        animationSpec = NavMotion.LabelColor,
        label = "sidebarItemContent",
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = NavMotion.LabelColor,
        label = "sidebarItemIndicator",
    )

    val itemContent: @Composable () -> Unit = {
        Box(
            modifier =
                modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(containerColor)
                    .then(
                        if (showLabel) {
                            Modifier
                        } else {
                            Modifier.semantics { contentDescription = label }
                        },
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        onClick = onClick,
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(3.dp)
                        .height(20.dp)
                        .clip(CircleShape)
                        .background(indicatorColor),
            )

            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (showLabel) 12.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement =
                    if (showLabel) {
                        Arrangement.spacedBy(12.dp)
                    } else {
                        Arrangement.Center
                    },
            ) {
                icon()

                if (showLabel) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    if (showLabel) {
        itemContent()
    } else {
        GainfulPlainTooltip(
            text = label,
            placement = GainfulTooltipPlacement.End,
        ) {
            itemContent()
        }
    }
}
