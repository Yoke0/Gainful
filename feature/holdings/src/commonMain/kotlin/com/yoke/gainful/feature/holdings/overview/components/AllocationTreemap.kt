package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import com.yoke.gainful.ui.TreemapItem
import com.yoke.gainful.ui.computeTreemapRects
import kotlin.math.sqrt

internal data class AllocationBlockTypography(
    val nameSp: Float,
    val pctSp: Float,
    val paddingDp: Float,
    val visible: Boolean,
)

/** Radius shared by the expanded treemap container and every treemap block. */
internal val AllocationBlockRadius = 6.dp

internal fun allocationBlockTypography(
    widthPx: Float,
    heightPx: Float,
    density: Float,
): AllocationBlockTypography {
    val area = widthPx * heightPx
    val nameSp = (sqrt(area) / 7.6f / density).coerceIn(9f, 26f)
    val pctSp = maxOf(7f, nameSp * 0.62f)
    val visible =
        widthPx > maxOf(34f * density, nameSp * density * 2.6f) &&
            heightPx > maxOf(24f * density, nameSp * density * 2.1f)
    val paddingDp = (nameSp * 0.34f).coerceIn(4f, 12f)
    return AllocationBlockTypography(
        nameSp = nameSp,
        pctSp = pctSp,
        paddingDp = paddingDp,
        visible = visible,
    )
}

internal fun allocationTooltipLabel(
    name: String,
    percentage: Float,
): String = "$name ${percentage.formatPercentage()}%"

internal fun shouldShowAllocationTooltip(
    labelVisible: Boolean,
    labelTruncated: Boolean,
): Boolean = !labelVisible || labelTruncated

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun AllocationTreemap(
    items: List<AllocationItem>,
    allocationOpen: Boolean,
    progress: State<Float>,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val densityValue = density.density
        val labelClip = rememberAllocationLabelClip()

        val treemapItems =
            remember(items) {
                items.map { item ->
                    TreemapItem(
                        name = item.name,
                        percentage = item.percentage,
                        key = item.assetId,
                    )
                }
            }
        val itemsByKey = remember(items) { items.associateBy { it.assetId } }
        val rects =
            remember(treemapItems, widthPx, heightPx, densityValue) {
                computeTreemapRects(
                    items = treemapItems,
                    x = 0f,
                    y = 0f,
                    width = widthPx,
                    height = heightPx,
                    gapPx = 3f * densityValue,
                )
            }
        val truncatedNames = remember(items) { mutableStateMapOf<String, Boolean>() }

        rects.forEach { rect ->
            val item = itemsByKey[rect.item.key] ?: return@forEach
            val xDp = with(density) { rect.x.toDp() }
            val yDp = with(density) { rect.y.toDp() }
            val widthDp = with(density) { rect.width.toDp() }
            val heightDp = with(density) { rect.height.toDp() }
            val typography =
                remember(rect.width, rect.height, densityValue) {
                    allocationBlockTypography(rect.width, rect.height, densityValue)
                }
            val showTooltip =
                shouldShowAllocationTooltip(
                    labelVisible = typography.visible,
                    labelTruncated = truncatedNames[item.assetId] == true,
                )
            val blockModifier =
                Modifier
                    .offset { IntOffset(xDp.roundToPx(), yDp.roundToPx()) }
                    .size(widthDp, heightDp)
            val blockContent: @Composable () -> Unit = {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                shape = RoundedCornerShape(lerpDp(3f, AllocationBlockRadius.value, progress.value))
                                clip = true
                            }
                            .semantics {
                                contentDescription = "${item.name} ${item.percentage.formatPercentage()}%"
                            },
                ) {
                    Box(
                        modifier =
                            Modifier
                                .matchParentSize()
                                .allocationSharedElement(
                                    key = AllocationSharedKey(item.assetId),
                                    sharedTransitionScope = sharedTransitionScope,
                                    visible = allocationOpen,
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

            if (showTooltip) {
                GainfulPlainTooltip(
                    text = allocationTooltipLabel(item.name, item.percentage),
                    modifier = blockModifier,
                ) {
                    blockContent()
                }
            } else {
                Box(modifier = blockModifier) {
                    blockContent()
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            rects.forEach { rect ->
                val item = itemsByKey[rect.item.key] ?: return@forEach
                val typography =
                    remember(rect.width, rect.height, densityValue) {
                        allocationBlockTypography(rect.width, rect.height, densityValue)
                    }
                if (!typography.visible) return@forEach

                val xDp = with(density) { rect.x.toDp() }
                val yDp = with(density) { rect.y.toDp() }
                val widthDp = with(density) { rect.width.toDp() }
                val heightDp = with(density) { rect.height.toDp() }

                Box(
                    modifier =
                        Modifier
                            .offset { IntOffset(xDp.roundToPx(), yDp.roundToPx()) }
                            .size(widthDp, heightDp)
                            .padding(horizontal = typography.paddingDp.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = item.name,
                            color = Color.White,
                            fontSize = typography.nameSp.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.25).sp,
                            lineHeight = (typography.nameSp * 1.08f).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { result ->
                                truncatedNames[item.assetId] = result.hasVisualOverflow
                            },
                            modifier =
                                Modifier.allocationSharedBounds(
                                    key = AllocationNameKey(item.assetId),
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    zIndexInOverlay = 2f,
                                    clipInOverlayDuringTransition = labelClip,
                                ),
                        )
                        Text(
                            text = "${item.percentage.formatPercentage()}%",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = typography.pctSp.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = typography.pctSp.sp,
                            maxLines = 1,
                            modifier =
                                Modifier.allocationSharedBounds(
                                    key = AllocationPctKey(item.assetId),
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    zIndexInOverlay = 2f,
                                    clipInOverlayDuringTransition = labelClip,
                                ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * A colored weight segment. At progress 0 it is a 3dp bar segment; at 1 it is a 6dp treemap block
 * with the prototype's diagonal highlight.
 */
@Composable
internal fun AllocationSegment(
    progress: State<Float>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .graphicsLayer {
                    shape = RoundedCornerShape(lerpDp(3f, AllocationBlockRadius.value, progress.value))
                    clip = true
                }
                .background(color),
    ) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .drawWithCache {
                        val fraction = progress.value
                        val highlightAlpha = 0.11f * fraction
                        val brush =
                            Brush.linearGradient(
                                colorStops =
                                    arrayOf(
                                        0f to Color.White.copy(alpha = highlightAlpha),
                                        0.55f to Color.Transparent,
                                    ),
                                start = Offset.Zero,
                                end = Offset(size.width, size.height),
                            )
                        val borderAlpha = 0.045f + (0.055f - 0.045f) * fraction
                        val borderColor = Color.White.copy(alpha = borderAlpha)
                        val borderWidth = 1.dp.toPx()
                        val radius = lerpDp(3f, AllocationBlockRadius.value, fraction).toPx()
                        onDrawBehind {
                            drawRect(brush)
                            drawRoundRect(
                                color = borderColor,
                                topLeft = Offset(borderWidth / 2f, borderWidth / 2f),
                                size = Size(size.width - borderWidth, size.height - borderWidth),
                                cornerRadius = CornerRadius((radius - borderWidth / 2f).coerceAtLeast(0f)),
                                style = Stroke(borderWidth),
                            )
                        }
                    },
        )
    }
}

private fun lerpDp(start: Float, stop: Float, fraction: Float) = (start + (stop - start) * fraction).dp
