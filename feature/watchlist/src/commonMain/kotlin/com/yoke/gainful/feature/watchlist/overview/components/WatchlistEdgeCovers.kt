package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity

/**
 * Gold gradients that hint at content hidden above and below the list viewport.
 *
 * Heights follow the hidden distance and stop at one row, so they collapse to zero at the edges.
 * The fade edge is a wide arc (deeper in the middle) instead of a straight line: a radial gradient
 * whose centre sits outside the card makes the alpha contours follow that arc. Drawn in the draw
 * phase, so scrolling only invalidates the draw.
 */
@Composable
internal fun WatchlistEdgeCovers(
    scrollState: ScrollState,
    rowHeightPx: Float,
    modifier: Modifier = Modifier,
) {
    val fadePx = with(LocalDensity.current) { EdgeCoverFade.toPx() }
    val coverColor = MaterialTheme.colorScheme.primary
    // The colour stops are constant; only the overall alpha follows the scroll offset.
    val coverBrush = remember(coverColor) { createEdgeCoverBrush(coverColor) }

    Canvas(modifier = modifier) {
        val scroll = scrollState.value.toFloat()

        val topHeight = edgeCoverHeightPx(scroll, rowHeightPx)
        if (topHeight > 0f) {
            drawEdgeCover(coverBrush, height = topHeight, fade = (topHeight / fadePx).coerceIn(0f, 1f), fromBottom = false)
        }

        val bottomHeight = edgeCoverHeightPx(scrollState.maxValue - scroll, rowHeightPx)
        if (bottomHeight > 0f) {
            drawEdgeCover(coverBrush, height = bottomHeight, fade = (bottomHeight / fadePx).coerceIn(0f, 1f), fromBottom = true)
        }
    }
}

private fun createEdgeCoverBrush(color: Color): Brush {
    val colorStops =
        (
            listOf(0f to color.copy(alpha = COVER_EDGE_ALPHA)) +
                (0..COVER_FADE_STEPS).map { step ->
                    val progress = step.toFloat() / COVER_FADE_STEPS
                    val fraction = edgeFraction() + (1f - edgeFraction()) * progress
                    fraction to color.copy(alpha = COVER_EDGE_ALPHA * edgeCoverAlphaFraction(progress))
                }
        ).toTypedArray()
    return Brush.radialGradient(*colorStops, center = Offset(0f, gradientCenterY()), radius = EDGE_COVER_GRADIENT_RADIUS)
}

private fun edgeFraction(): Float = -gradientCenterY() / EDGE_COVER_GRADIENT_RADIUS

private fun gradientCenterY(): Float = 1f - EDGE_COVER_GRADIENT_RADIUS

/**
 * Fills an arc-shaped band whose alpha fades from [COVER_EDGE_ALPHA] at the card edge to
 * full transparency along the arc, leaving the middle of the band deeper than its sides.
 */
private fun DrawScope.drawEdgeCover(
    brush: Brush,
    height: Float,
    fade: Float,
    fromBottom: Boolean,
) {
    if (size.width <= 0f || size.height <= 0f || height <= 0f) return
    withTransform({
        translate(left = size.width / 2f, top = if (fromBottom) size.height else 0f)
        scale(
            scaleX = size.width / (2f * EdgeCoverNormalizedHalfWidth),
            scaleY = if (fromBottom) -height else height,
            pivot = Offset.Zero,
        )
    }) {
        drawRect(
            brush = brush,
            topLeft = Offset(-EdgeCoverNormalizedHalfWidth, 0f),
            size = Size(2f * EdgeCoverNormalizedHalfWidth, 1f),
            alpha = fade,
        )
    }
}

private const val COVER_EDGE_ALPHA = 0.18f
private const val COVER_FADE_STEPS = 8
