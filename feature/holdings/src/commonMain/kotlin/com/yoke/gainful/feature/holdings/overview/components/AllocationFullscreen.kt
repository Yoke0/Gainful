package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.LocalContentAreaBounds
import com.yoke.gainful.designsystem.components.LocalIsDesktopPlatform
import com.yoke.gainful.designsystem.components.LocalTopAppBarHeight
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.platform.platformNavigationBarsPadding
import com.yoke.gainful.designsystem.transition.LocalSharedLabelOverlay
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.investment_weight
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun AllocationFullscreen(
    items: List<AllocationItem>,
    allocationOpen: Boolean,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = rememberAllocationProgress(allocationOpen)
    val buttonProgress = rememberAllocationButtonProgress(allocationOpen)
    val density = LocalDensity.current
    val labelOverlay = LocalSharedLabelOverlay.current

    SideEffect {
        labelOverlay.progress = { progress.value }
    }

    val chromeAlpha =
        rememberContentAlpha(
            open = allocationOpen,
            openSpec =
                tween(
                    durationMillis = 220,
                    delayMillis = 320,
                    easing = AllocationDecelerateEasing,
                ),
            closeSpec =
                tween(
                    durationMillis = 140,
                    easing = AllocationAccelerateEasing,
                ),
        )

    val contentElevation =
        with(sharedTransitionScope) {
            Modifier.renderInSharedTransitionScopeOverlay(zIndexInOverlay = 0f)
        }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val rootWidthPx = constraints.maxWidth
        val rootHeightPx = constraints.maxHeight
        val contentBounds = LocalContentAreaBounds.current
        val desktop = LocalIsDesktopPlatform.current
        val panelLeftPx: Int
        val panelTopPx: Int
        val panelWidthPx: Int
        val panelHeightPx: Int
        if (desktop) {
            val contentLeftPx = contentBounds?.leftPx ?: 0
            val contentTopPx = contentBounds?.topPx ?: 0
            val contentWidthPx = contentBounds?.widthPx?.takeIf { it > 0 } ?: rootWidthPx
            val contentHeightPx = contentBounds?.heightPx?.takeIf { it > 0 } ?: rootHeightPx
            panelWidthPx = minOf(contentWidthPx, with(density) { PageContentMaxWidth.roundToPx() })
            panelLeftPx = contentLeftPx + (contentWidthPx - panelWidthPx) / 2
            panelTopPx = contentTopPx
            panelHeightPx = contentHeightPx
        } else {
            panelLeftPx = 0
            panelTopPx = 0
            panelWidthPx = rootWidthPx
            panelHeightPx = rootHeightPx
        }
        val panelFullBounds =
            Rect(
                left = panelLeftPx.toFloat(),
                top = panelTopPx.toFloat(),
                right = (panelLeftPx + panelWidthPx).toFloat(),
                bottom = (panelTopPx + panelHeightPx).toFloat(),
            )

        SideEffect {
            labelOverlay.fullBounds = panelFullBounds
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    },
        )

        val panelModifier =
            Modifier
                .offset { IntOffset(panelLeftPx, panelTopPx) }
                .width(with(density) { panelWidthPx.toDp() })
                .height(with(density) { panelHeightPx.toDp() })

        Box(modifier = panelModifier) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .allocationSharedElement(
                            key = AllocationContainerKey,
                            sharedTransitionScope = sharedTransitionScope,
                            visible = allocationOpen,
                            zIndexInOverlay = -2f,
                        ),
            ) {
                AllocationPanelSurface(
                    progress = progress,
                    modifier = Modifier.fillMaxSize(),
                    keepCardFrame = desktop,
                )
            }

            // Match the page top bar; status and navigation insets keep the header clear of system
            // chrome.
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .platformNavigationBarsPadding()
                        .statusBarsPadding()
                        .padding(
                            start = 13.dp,
                            end = 13.dp,
                            bottom = 10.dp,
                        ),
            ) {
                AllocationHeader(
                    allocationOpen = allocationOpen,
                    progress = progress,
                    buttonProgress = buttonProgress,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onDismiss = onDismiss,
                )

                Spacer(modifier = Modifier.size(12.dp))

                AllocationTreemapArea(
                    items = items,
                    allocationOpen = allocationOpen,
                    progress = progress,
                    chromeAlpha = chromeAlpha,
                    elevation = contentElevation,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AllocationHeader(
    allocationOpen: Boolean,
    progress: State<Float>,
    buttonProgress: State<Float>,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onDismiss: () -> Unit,
) {
    val topAppBarHeight = LocalTopAppBarHeight.current

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(topAppBarHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.investment_weight),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier.allocationSharedBounds(
                        key = AllocationTitleKey,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        zIndexInOverlay = 3f,
                    ),
            )
        }

        Box(
            modifier =
                Modifier
                    .size(36.dp)
                    .allocationSharedElement(
                        key = AllocationButtonKey,
                        sharedTransitionScope = sharedTransitionScope,
                        visible = allocationOpen,
                        zIndexInOverlay = 4f,
                    ),
        ) {
            AllocationButton(
                progress = progress,
                faceProgress = buttonProgress,
                isExpanded = true,
                modifier = Modifier.fillMaxSize(),
                onClick = onDismiss,
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AllocationTreemapArea(
    items: List<AllocationItem>,
    allocationOpen: Boolean,
    progress: State<Float>,
    chromeAlpha: State<Float>,
    elevation: Modifier,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .then(elevation)
                    .graphicsLayer { alpha = chromeAlpha.value }
                    .clip(RoundedCornerShape(AllocationBlockRadius))
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.38f)),
        ) {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .drawBehind {
                            drawRect(
                                brush =
                                    Brush.radialGradient(
                                        colors =
                                            listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.18f),
                                            ),
                                        center = center,
                                        radius = maxOf(size.width, size.height) * 0.72f,
                                    ),
                            )
                        },
            )
        }

        AllocationTreemap(
            items = items,
            allocationOpen = allocationOpen,
            progress = progress,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            modifier =
                Modifier
                    .fillMaxSize(),
        )
    }
}

@Composable
private fun rememberContentAlpha(
    open: Boolean,
    openSpec: AnimationSpec<Float>,
    closeSpec: AnimationSpec<Float>,
): State<Float> {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(open) {
        alpha.animateTo(
            targetValue = if (open) 1f else 0f,
            animationSpec = if (open) openSpec else closeSpec,
        )
    }
    return alpha.asState()
}
