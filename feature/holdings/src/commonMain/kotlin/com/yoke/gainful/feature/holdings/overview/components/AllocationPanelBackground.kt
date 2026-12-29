package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp

@Composable
internal fun rememberAllocationProgress(open: Boolean): State<Float> {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(open) {
        progress.animateTo(
            targetValue = if (open) 1f else 0f,
            animationSpec =
                tween(
                    durationMillis = ALLOCATION_MORPH_DURATION,
                    easing = AllocationMorphEasing,
                ),
        )
    }
    return progress.asState()
}

/**
 * The card/expanded surface. At 0 it is the card (14dp, Midnight850, 1dp border); at 1 it is
 * the expanded card surface (14dp, Midnight850, no border on mobile; the desktop panel keeps
 * the card frame).
 *
 * The shape and colors are resolved in the layer/draw phase so the 500ms morph does not
 * recompose either side of the transition.
 */
@Composable
internal fun AllocationPanelSurface(
    progress: State<Float>,
    modifier: Modifier = Modifier,
    keepCardFrame: Boolean = false,
) {
    val border = MaterialTheme.colorScheme.outlineVariant
    val card = MaterialTheme.colorScheme.surfaceContainer
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .graphicsLayer {
                    val shapeFraction = if (keepCardFrame) 0f else progress.value
                    shape = RoundedCornerShape(lerp(14.dp, 0.dp, shapeFraction))
                    clip = true
                }
                .drawBehind {
                    val fraction = progress.value
                    drawRect(color = card)

                    val borderWidth =
                        if (keepCardFrame) {
                            1.dp.toPx()
                        } else {
                            lerp(1.dp, 0.dp, fraction).toPx()
                        }
                    if (borderWidth > 0.01f) {
                        val shapeFraction = if (keepCardFrame) 0f else fraction
                        val radius = lerp(14.dp, 0.dp, shapeFraction).toPx()
                        val inset = borderWidth / 2f
                        drawRoundRect(
                            color = border.copy(alpha = if (keepCardFrame) 1f else 1f - fraction),
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - borderWidth, size.height - borderWidth),
                            cornerRadius = CornerRadius((radius - inset).coerceAtLeast(0f)),
                            style = Stroke(borderWidth),
                        )
                    }
                },
    )
}
