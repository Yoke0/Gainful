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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.components.LocalSharedLabelOverlay
import com.yoke.gainful.designsystem.theme.Blue
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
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
    val legendOffset = with(density) { 8.dp.toPx() }
    val labelOverlay = LocalSharedLabelOverlay.current

    SideEffect {
        labelOverlay.progress = { progress.value }
    }

    val ambientAlpha =
        rememberContentAlpha(
            open = allocationOpen,
            openSpec =
                tween(
                    durationMillis = 420,
                    delayMillis = 80,
                    easing = AllocationDecelerateEasing,
                ),
            closeSpec =
                tween(
                    durationMillis = 180,
                    easing = AllocationAccelerateEasing,
                ),
        )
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
    val legendAlpha =
        rememberContentAlpha(
            open = allocationOpen,
            openSpec =
                tween(
                    durationMillis = 240,
                    delayMillis = 400,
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
    val ambientElevation =
        with(sharedTransitionScope) {
            Modifier.renderInSharedTransitionScopeOverlay(zIndexInOverlay = -1f)
        }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    },
        )

        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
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
                )
            }

            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(ambientElevation)
                        .graphicsLayer { alpha = ambientAlpha.value }
                        .drawBehind {
                            drawRect(
                                brush =
                                    Brush.radialGradient(
                                        colors = listOf(Gold.copy(alpha = 0.10f), Color.Transparent),
                                        center = Offset(size.width * 0.88f, 0f),
                                        radius = size.width * 0.9f,
                                    ),
                            )
                            drawRect(
                                brush =
                                    Brush.radialGradient(
                                        colors = listOf(Blue.copy(alpha = 0.055f), Color.Transparent),
                                        center = Offset(0f, size.height * 0.06f),
                                        radius = size.width * 0.75f,
                                    ),
                            )
                        },
            )

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val windowWidth =
                    with(density) {
                        LocalWindowInfo.current.containerSize.width.toDp()
                    }
                val wide = windowWidth >= 600.dp

                Box(
                    modifier =
                        Modifier
                            .widthIn(max = 960.dp)
                            .fillMaxWidth()
                            .fillMaxHeight(),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                                .statusBarsPadding()
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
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

                        if (wide) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                            ) {
                                AllocationTreemapArea(
                                    items = items,
                                    allocationOpen = allocationOpen,
                                    progress = progress,
                                    chromeAlpha = chromeAlpha,
                                    elevation = contentElevation,
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Box(
                                    modifier =
                                        Modifier
                                            .width(320.dp)
                                            .fillMaxHeight()
                                            .then(contentElevation)
                                            .graphicsLayer {
                                                alpha = legendAlpha.value
                                                translationY = (1f - legendAlpha.value) * legendOffset
                                            },
                                ) {
                                    AllocationLegend(
                                        items = items,
                                        columns = 1,
                                        modifier =
                                            Modifier
                                                .fillMaxSize()
                                                .verticalScroll(rememberScrollState()),
                                    )
                                }
                            }
                        } else {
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
                            Spacer(modifier = Modifier.size(10.dp))
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .then(contentElevation)
                                        .graphicsLayer {
                                            alpha = legendAlpha.value
                                            translationY = (1f - legendAlpha.value) * legendOffset
                                        },
                            ) {
                                AllocationLegend(
                                    items = items,
                                    columns = 2,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 200.dp)
                                            .verticalScroll(rememberScrollState()),
                                )
                            }
                        }
                    }
                }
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
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.investment_weight),
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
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
                isCloseButton = true,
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
                    .background(Card.copy(alpha = 0.38f)),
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
private fun AllocationLegend(
    items: List<AllocationItem>,
    columns: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        items.chunked(columns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                rowItems.forEach { item ->
                    Row(
                        modifier =
                            Modifier
                                .weight(1f)
                                .heightIn(min = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(item.color),
                        )
                        Text(
                            text = item.name,
                            fontSize = 9.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${item.percentage.formatPercentage()}%",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            color = TextPrimary,
                            maxLines = 1,
                        )
                    }
                }
                if (columns > 1 && rowItems.size < columns) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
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
