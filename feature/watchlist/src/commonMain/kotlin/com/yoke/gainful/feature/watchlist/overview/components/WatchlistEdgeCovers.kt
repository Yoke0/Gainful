package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import com.yoke.gainful.designsystem.theme.Gold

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

    Canvas(modifier = modifier.fillMaxSize()) {
        val scroll = scrollState.value.toFloat()

        val topHeight = edgeCoverHeightPx(scroll, rowHeightPx)
        if (topHeight > 0f) {
            drawEdgeCover(height = topHeight, fade = (topHeight / fadePx).coerceIn(0f, 1f), fromBottom = false)
        }

        val bottomHeight = edgeCoverHeightPx(scrollState.maxValue - scroll, rowHeightPx)
        if (bottomHeight > 0f) {
            drawEdgeCover(height = bottomHeight, fade = (bottomHeight / fadePx).coerceIn(0f, 1f), fromBottom = true)
        }
    }
}

/**
 * Fills an arc-shaped band whose alpha fades from [COVER_EDGE_ALPHA] at the card edge to
 * full transparency along the arc, leaving the middle of the band deeper than its sides.
 */
private fun DrawScope.drawEdgeCover(
    height: Float,
    fade: Float,
    fromBottom: Boolean,
) {
    if (size.width <= 0f || size.height <= 0f || height <= 0f) return
    // Keep shader coordinates fixed even when the band is only a fraction of a pixel tall.
    // A screen-space circle would put its centre/radius arbitrarily far away as height -> 0,
    // causing precision loss and a solid rectangular strip on some GPUs.
    val radius = EDGE_COVER_GRADIENT_RADIUS
    val centerY = 1f - radius
    val edgeFraction = -centerY / radius
    val outerEdgeAlpha = COVER_EDGE_ALPHA * fade
    // Ease out to zero alpha before the radius ends, instead of clipping a still-visible colour.
    // The radial shader then clamps to transparent, preserving the arc without a hard boundary.
    val colorStops =
        (
            listOf(0f to Gold.copy(alpha = outerEdgeAlpha)) +
                (0..COVER_FADE_STEPS).map { step ->
                    val progress = step.toFloat() / COVER_FADE_STEPS
                    val fraction = edgeFraction + (1f - edgeFraction) * progress
                    fraction to Gold.copy(alpha = outerEdgeAlpha * edgeCoverAlphaFraction(progress))
                }
        ).toTypedArray()
    withTransform({
        translate(left = size.width / 2f, top = if (fromBottom) size.height else 0f)
        scale(
            scaleX = size.width / (2f * EdgeCoverNormalizedHalfWidth),
            scaleY = if (fromBottom) -height else height,
            pivot = Offset.Zero,
        )
    }) {
        drawRect(
            brush = Brush.radialGradient(*colorStops, center = Offset(0f, centerY), radius = radius),
            topLeft = Offset(-EdgeCoverNormalizedHalfWidth, 0f),
            size = Size(2f * EdgeCoverNormalizedHalfWidth, 1f),
        )
    }
}

private const val COVER_EDGE_ALPHA = 0.18f
private const val COVER_FADE_STEPS = 8
