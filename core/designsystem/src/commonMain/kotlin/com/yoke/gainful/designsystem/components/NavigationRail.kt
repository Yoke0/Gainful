package com.yoke.gainful.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.app_icon
import org.jetbrains.compose.resources.painterResource

val NavigationRailWidth = 80.dp

@Composable
fun NavigationRail(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val targetWidthPx = with(density) { if (visible) NavigationRailWidth.roundToPx() else 0 }
    val animatedWidth =
        animateIntAsState(
            targetValue = targetWidthPx,
            animationSpec = tween(durationMillis = 300),
            label = "railWidth",
        )

    Box(
        modifier =
            modifier
                // Animate the constraint in the layout phase so the rail's content is not
                // recomposed on every frame of the show/hide transition.
                .layout { measurable, constraints ->
                    val width = animatedWidth.value.coerceIn(0, constraints.maxWidth)
                    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(width, placeable.height) { placeable.place(0, 0) }
                }
                .fillMaxHeight()
                .clipToBounds(),
    ) {
        Column(
            modifier =
                Modifier
                    .width(NavigationRailWidth)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f))
                    .drawBehind {
                        drawLine(
                            color = outlineColor,
                            start = Offset(size.width, 0f),
                            end = Offset(size.width, size.height),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                    .padding(top = 24.dp, bottom = 20.dp)
                    .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Brand
            Image(
                painter = painterResource(Res.drawable.app_icon),
                contentDescription = "Gainful",
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(22.dp)),
                contentScale = ContentScale.Crop,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Nav items
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                content = content,
            )
        }
    }
}

@Composable
fun NavigationRailItem(
    onClick: () -> Unit,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
    label: @Composable () -> Unit,
) {
    val indicatorColor = MaterialTheme.colorScheme.primary
    val selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
    val bgAlpha by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "railItemBackground",
    )
    val indicator by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = NavMotion.Move,
        label = "railItemIndicator",
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val iconScale by animateFloatAsState(
        targetValue = if (pressed) NavMotion.PRESS_SCALE else 1f,
        animationSpec = NavMotion.Press,
        label = "railItemPress",
    )

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                )
                .drawBehind {
                    // Selection fade is read in the draw phase.
                    if (bgAlpha > 0f) {
                        drawRect(selectedContainerColor.copy(alpha = 0.15f * bgAlpha))
                    }
                    if (indicator > 0f) {
                        val barHeight = 28.dp.toPx() * indicator
                        drawRoundRect(
                            color = indicatorColor.copy(alpha = indicator),
                            topLeft = Offset(4.dp.toPx(), (size.height - barHeight) / 2f),
                            size = Size(3.dp.toPx(), barHeight),
                            cornerRadius = CornerRadius(4.dp.toPx()),
                        )
                    }
                }
                .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier =
                    Modifier.graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
            ) {
                icon()
            }
            label()
        }
    }
}
