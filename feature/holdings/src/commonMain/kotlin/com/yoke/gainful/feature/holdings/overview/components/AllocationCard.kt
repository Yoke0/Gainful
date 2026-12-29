package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.transition.LocalSharedLabelOverlay
import gainful.core.designsystem.generated.resources.ic_fullscreen
import gainful.core.designsystem.generated.resources.ic_fullscreen_exit
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.exit_fullscreen
import gainful.feature.holdings.generated.resources.fullscreen
import gainful.feature.holdings.generated.resources.investment_weight
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun rememberAllocationButtonProgress(open: Boolean): State<Float> {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(open) {
        progress.animateTo(
            targetValue = if (open) 1f else 0f,
            animationSpec =
                tween(
                    durationMillis = 160,
                    easing = AllocationMorphEasing,
                ),
        )
    }
    return progress.asState()
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun AllocationCard(
    items: List<AllocationItem>,
    allocationOpen: Boolean,
    onOpenAllocation: () -> Unit,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
) {
    if (items.isEmpty() || sharedTransitionScope == null) return

    val progress = rememberAllocationProgress(allocationOpen)
    val buttonProgress = rememberAllocationButtonProgress(allocationOpen)
    val cardColor = MaterialTheme.colorScheme.surfaceContainer
    val labelOverlay = LocalSharedLabelOverlay.current
    val labelClip = rememberAllocationLabelClip()
    val legendScrollState = rememberScrollState()
    // Scroll-state getters are O(1) reads over `value`; derive the booleans so the legend only
    // recomposes when a fade actually appears or disappears.
    val legendStartFade by remember(legendScrollState) {
        derivedStateOf { legendScrollState.canScrollBackward }
    }
    val legendEndFade by remember(legendScrollState) {
        derivedStateOf { legendScrollState.canScrollForward }
    }

    SideEffect {
        labelOverlay.progress = { progress.value }
    }

    Box(
        modifier =
            modifier
                .fillMaxWidth(),
    ) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .allocationSharedElement(
                        key = AllocationContainerKey,
                        sharedTransitionScope = sharedTransitionScope,
                        visible = !allocationOpen,
                        zIndexInOverlay = -2f,
                    ),
        ) {
            AllocationPanelSurface(
                progress = progress,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 13.dp, top = 11.dp, end = 13.dp, bottom = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedVisibility(
                    visible = !allocationOpen,
                    enter = fadeIn(tween(1)),
                    exit = fadeOut(tween(ALLOCATION_MORPH_DURATION)),
                ) {
                    Text(
                        text = stringResource(Res.string.investment_weight),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier =
                            Modifier.allocationSharedBounds(
                                key = AllocationTitleKey,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = this,
                                zIndexInOverlay = 3f,
                            ),
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .height(27.dp)
                            .wrapContentWidth()
                            .allocationSharedElement(
                                key = AllocationButtonKey,
                                sharedTransitionScope = sharedTransitionScope,
                                visible = !allocationOpen,
                                zIndexInOverlay = 4f,
                            ),
                ) {
                    AllocationButton(
                        progress = progress,
                        faceProgress = buttonProgress,
                        isExpanded = false,
                        modifier =
                            Modifier
                                .fillMaxHeight()
                                .wrapContentWidth(),
                        onClick = onOpenAllocation,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .graphicsLayer {
                            shape = RoundedCornerShape(lerpDp(5f, 6f, progress.value))
                            clip = true
                        },
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items.forEachIndexed { index, item ->
                    key(item.assetId) {
                        val intro = remember { Animatable(0f) }
                        LaunchedEffect(Unit) {
                            intro.animateTo(
                                targetValue = 1f,
                                animationSpec =
                                    tween(
                                        durationMillis = 500,
                                        delayMillis = index * 38,
                                        easing = AllocationSegInEasing,
                                    ),
                            )
                        }
                        LaunchedEffect(allocationOpen) {
                            if (allocationOpen) intro.snapTo(1f)
                        }

                        Box(
                            modifier =
                                Modifier
                                    .weight(item.percentage)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        alpha = intro.value
                                        scaleX = 0.25f + 0.75f * intro.value
                                        // Design grows each segment from its left edge.
                                        transformOrigin = TransformOrigin(0f, 0.5f)
                                    },
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .matchParentSize()
                                        .allocationSharedElement(
                                            key = AllocationSharedKey(item.assetId),
                                            sharedTransitionScope = sharedTransitionScope,
                                            visible = !allocationOpen,
                                            zIndexInOverlay = 1f,
                                        ),
                            ) {
                                AllocationSegment(
                                    progress = progress,
                                    color = item.color,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedVisibility(
                visible = !allocationOpen,
                enter = fadeIn(tween(1)),
                exit = fadeOut(tween(ALLOCATION_MORPH_DURATION)),
            ) {
                val legendScope = this
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(legendScrollState)
                                .onGloballyPositioned { labelOverlay.viewport = it.boundsInRoot() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(item.color),
                                )
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier =
                                        Modifier
                                            .widthIn(max = 64.dp)
                                            .allocationSharedBounds(
                                                key = AllocationNameKey(item.assetId),
                                                sharedTransitionScope = sharedTransitionScope,
                                                animatedVisibilityScope = legendScope,
                                                zIndexInOverlay = 2f,
                                                clipInOverlayDuringTransition = labelClip,
                                            ),
                                )
                                Text(
                                    text = "${item.percentage.formatPercentage()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    modifier =
                                        Modifier.allocationSharedBounds(
                                            key = AllocationPctKey(item.assetId),
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedVisibilityScope = legendScope,
                                            zIndexInOverlay = 2f,
                                            clipInOverlayDuringTransition = labelClip,
                                        ),
                                )
                            }
                        }
                    }

                    if (legendStartFade) {
                        Box(
                            modifier =
                                Modifier
                                    .matchParentSize()
                                    .drawBehind {
                                        drawRect(
                                            brush =
                                                Brush.horizontalGradient(
                                                    0f to cardColor,
                                                    0.14f to Color.Transparent,
                                                    1f to Color.Transparent,
                                                ),
                                        )
                                    },
                        )
                    }
                    if (legendEndFade) {
                        Box(
                            modifier =
                                Modifier
                                    .matchParentSize()
                                    .drawBehind {
                                        drawRect(
                                            brush =
                                                Brush.horizontalGradient(
                                                    0f to Color.Transparent,
                                                    0.86f to Color.Transparent,
                                                    1f to cardColor,
                                                ),
                                        )
                                    },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared button used by the card's fullscreen icon and the expanded exit-fullscreen button. The
 * container is measured at the animated shared bounds; the two faces crossfade over the first
 * 160ms.
 */
@Composable
internal fun AllocationButton(
    progress: State<Float>,
    faceProgress: State<Float>,
    isExpanded: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val fullscreenLabel = stringResource(Res.string.fullscreen)
    val exitFullscreenLabel = stringResource(Res.string.exit_fullscreen)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainer
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val buttonShape = remember(progress) { AllocationButtonShape(progress) }

    val buttonLabel = if (isExpanded) exitFullscreenLabel else fullscreenLabel

    GainfulPlainTooltip(text = buttonLabel) {
        Box(
            modifier =
                modifier
                    .graphicsLayer {
                        shape = RoundedCornerShape(lerpDp(8f, 18f, progress.value))
                        clip = true
                    }
                    .drawBehind {
                        drawRect(surfaceColor)
                        val borderWidth = 1.dp.toPx()
                        val inset = borderWidth / 2f
                        val radius = lerpDp(8f, 18f, progress.value).toPx()
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - borderWidth, size.height - borderWidth),
                            cornerRadius = CornerRadius((radius - inset).coerceAtLeast(0f)),
                            style = Stroke(borderWidth),
                        )
                    }
                    .semantics {
                        contentDescription = buttonLabel
                    }
                    .gainfulClickable(
                        shape = buttonShape,
                        role = Role.Button,
                        onClickLabel = buttonLabel,
                        onClick = onClick,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_fullscreen),
                contentDescription = null,
                modifier =
                    Modifier
                        .graphicsLayer { alpha = 1f - faceProgress.value }
                        .padding(horizontal = 8.dp)
                        .size(11.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                painter = painterResource(DsRes.drawable.ic_fullscreen_exit),
                contentDescription = null,
                modifier =
                    Modifier
                        .size(14.dp)
                        .graphicsLayer { alpha = faceProgress.value },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun lerpDp(start: Float, stop: Float, fraction: Float) = (start + (stop - start) * fraction).dp

private class AllocationButtonShape(
    private val progress: State<Float>,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline =
        RoundedCornerShape(lerpDp(8f, 18f, progress.value))
            .createOutline(size, layoutDirection, density)

    override fun equals(other: Any?): Boolean =
        other is AllocationButtonShape && other.progress === progress

    override fun hashCode(): Int = progress.hashCode()
}
