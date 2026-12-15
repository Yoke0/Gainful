package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yoke.gainful.ui.StockRowHeight
import kotlin.math.sqrt

/** Match the integer pixel height measured by Modifier.height, without per-row rounding drift. */
internal fun watchlistRowHeightPx(density: Density): Float = with(density) { StockRowHeight.roundToPx().toFloat() }

/** Edge band that starts an auto-scroll while a row is being dragged. */
internal val AutoScrollBand = 84.dp

/** Extra travel past the band before auto-scroll stops, so the edge does not flicker. */
internal val AutoScrollHysteresis = 20.dp

/** Height over which an edge cover fades in. */
internal val EdgeCoverFade = 8.dp

/** How much deeper the centre of an edge cover reaches than its sides, as a share of the height. */
internal const val EDGE_COVER_ARC_DEPTH = 0.45f

/** Fixed shader geometry: the tip is at y = 1, with the circle centre at y = 1 - radius. */
internal const val EDGE_COVER_GRADIENT_RADIUS = 2f

/** Half-width where the transparent arc intersects y = 1 - arcDepth. */
internal val EdgeCoverNormalizedHalfWidth: Float =
    sqrt(
        EDGE_COVER_GRADIENT_RADIUS * EDGE_COVER_GRADIENT_RADIUS -
            (EDGE_COVER_GRADIENT_RADIUS - EDGE_COVER_ARC_DEPTH) * (EDGE_COVER_GRADIENT_RADIUS - EDGE_COVER_ARC_DEPTH),
    )

private const val MIN_AUTO_SCROLL_STEP_DP = 1.2f
private const val MAX_AUTO_SCROLL_STEP_DP = 9f
private const val NANOS_PER_60_HZ_FRAME = 16_666_667f

/** Normalises speed across refresh rates while bounding jumps after a stalled frame. */
internal fun autoScrollFrameScale(elapsedNanos: Long): Float =
    (elapsedNanos / NANOS_PER_60_HZ_FRAME).coerceIn(0f, 2f)

/** Smoothstep fade with flat slopes at both ends, so the arc dissolves into full transparency. */
internal fun edgeCoverAlphaFraction(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return 1f - t * t * (3f - 2f * t)
}

/** Cover height follows the hidden distance and stops growing at one row. */
internal fun edgeCoverHeightPx(
    distancePx: Float,
    rowHeightPx: Float,
): Float = if (rowHeightPx <= 0f) 0f else distancePx.coerceIn(0f, rowHeightPx)

/**
 * Keeps the previous direction inside the widened band, unless an overlapping opposite edge
 * becomes nearer by more than the hysteresis distance.
 *
 * Returns -1 for up, 1 for down and 0 when the row is outside both bands.
 */
internal fun autoScrollDirection(
    current: Int,
    distanceToTopPx: Float,
    distanceToBottomPx: Float,
    bandPx: Float,
    hysteresisPx: Float,
): Int {
    if (bandPx <= 0f) return 0
    val nearTop = distanceToTopPx < bandPx
    val nearBottom = distanceToBottomPx < bandPx
    // In short viewports both bands can overlap. Retain the direction near their midpoint,
    // but allow the nearer opposite edge to win after crossing the hysteresis distance.
    if (current == -1 && distanceToTopPx <= bandPx + hysteresisPx &&
        (!nearBottom || distanceToTopPx <= distanceToBottomPx + hysteresisPx)
    ) {
        return -1
    }
    if (current == 1 && distanceToBottomPx <= bandPx + hysteresisPx &&
        (!nearTop || distanceToBottomPx <= distanceToTopPx + hysteresisPx)
    ) {
        return 1
    }
    return when {
        nearTop && nearBottom -> {
            when {
                distanceToTopPx < distanceToBottomPx -> -1
                distanceToBottomPx < distanceToTopPx -> 1
                else -> 0
            }
        }

        nearTop -> {
            -1
        }

        nearBottom -> {
            1
        }

        else -> {
            0
        }
    }
}

/** 0 at the band edge, 1 at the viewport edge. */
internal fun autoScrollIntensity(
    distanceToEdgePx: Float,
    bandPx: Float,
): Float = if (bandPx <= 0f) 0f else ((bandPx - distanceToEdgePx) / bandPx).coerceIn(0f, 1f)

/** Speed in dp per 60 Hz frame: barely moving on entering the band, fastest at the edge. */
internal fun autoScrollStepDp(intensity: Float): Float {
    val t = intensity.coerceIn(0f, 1f)
    return MIN_AUTO_SCROLL_STEP_DP + (MAX_AUTO_SCROLL_STEP_DP - MIN_AUTO_SCROLL_STEP_DP) * t * t
}
