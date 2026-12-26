package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.LocalSharedLabelOverlay
import com.yoke.gainful.designsystem.components.SharedLabelOverlayState

internal const val ALLOCATION_MORPH_DURATION = 500
internal const val ALLOCATION_OVERLAY_HOLD_DURATION = 530

internal val AllocationMorphEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
internal val AllocationDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
internal val AllocationAccelerateEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
internal val AllocationSegInEasing = CubicBezierEasing(0.2f, 0.75f, 0.25f, 1f)

internal val AllocationBoundsTransform =
    BoundsTransform { _, _ ->
        tween(
            durationMillis = ALLOCATION_MORPH_DURATION,
            easing = AllocationMorphEasing,
        )
    }

private val AllocationWidePanelMinWidth = 600.dp

internal data class AllocationPanelBounds(
    val leftPx: Int,
    val widthPx: Int,
)

/**
 * Resolves the expanded panel's horizontal bounds from the allocation card's root bounds.
 * The panel matches the page content width when the card bounds are available.
 */
internal fun resolveAllocationPanelBounds(
    cardBounds: AllocationPanelBounds?,
    rootWidthPx: Int,
): AllocationPanelBounds? {
    if (cardBounds == null || rootWidthPx <= 0) return null
    val width = cardBounds.widthPx.coerceIn(0, rootWidthPx)
    if (width <= 0) return null
    val left = cardBounds.leftPx.coerceIn(0, rootWidthPx - width)
    return AllocationPanelBounds(leftPx = left, widthPx = width)
}

/** True when the expanded panel has room for a treemap plus a legend column. */
internal fun allocationUsesWideLayout(panelWidth: Dp): Boolean = panelWidth >= AllocationWidePanelMinWidth

private val NoOverlayClip =
    object : SharedTransitionScope.OverlayClip {
        override fun getClipPath(
            sharedContentState: SharedTransitionScope.SharedContentState,
            bounds: Rect,
            layoutDirection: LayoutDirection,
            density: Density,
        ): Path? = null
    }

/**
 * Clips label shared elements to a rectangle that expands from the card's scrolling label viewport
 * to the expanded allocation panel. This keeps labels that are scrolled out of the card from
 * flying in from outside the card.
 */
@Composable
internal fun rememberAllocationLabelClip(): SharedTransitionScope.OverlayClip {
    val state = LocalSharedLabelOverlay.current
    return remember(state) { AllocationLabelOverlayClip(state) }
}

private class AllocationLabelOverlayClip(
    private val state: SharedLabelOverlayState,
) : SharedTransitionScope.OverlayClip {
    private val path = Path()

    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path? {
        val viewport = state.viewport
        val full = state.fullBounds
        if (viewport.width <= 0f || viewport.height <= 0f || full.width <= 0f || full.height <= 0f) {
            return null
        }

        val progress = state.progress().coerceIn(0f, 1f)
        val left = viewport.left + (full.left - viewport.left) * progress
        val top = viewport.top + (full.top - viewport.top) * progress
        val right = viewport.right + (full.right - viewport.right) * progress
        val bottom = viewport.bottom + (full.bottom - viewport.bottom) * progress

        // The clip path is in the lookahead scope's coordinate space; the expanded panel bounds
        // are reported in root coordinates, so they can be used directly.
        path.reset()
        path.addRect(Rect(left = left, top = top, right = right, bottom = bottom))
        return path
    }
}

/**
 * Shared element for content that is visually the same on both sides (surface, segment, button).
 * Both sides stay composed; [visible] decides which side owns the target bounds.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.allocationSharedElement(
    key: Any,
    sharedTransitionScope: SharedTransitionScope,
    visible: Boolean,
    zIndexInOverlay: Float,
): Modifier {
    val base = this
    return with(sharedTransitionScope) {
        val sharedState = rememberSharedContentState(key)
        base.sharedElementWithCallerManagedVisibility(
            sharedContentState = sharedState,
            visible = visible,
            boundsTransform = AllocationBoundsTransform,
            zIndexInOverlay = zIndexInOverlay,
        )
    }
}

/**
 * Shared bounds for content that changes style between card and expanded panel (title, labels).
 * The bounds use the same 500ms emphasized transform; the content itself crossfades.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.allocationSharedBounds(
    key: Any,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    zIndexInOverlay: Float,
    clipInOverlayDuringTransition: SharedTransitionScope.OverlayClip = NoOverlayClip,
): Modifier {
    val base = this
    return with(sharedTransitionScope) {
        val sharedState = rememberSharedContentState(key)
        base.sharedBounds(
            sharedContentState = sharedState,
            animatedVisibilityScope = animatedVisibilityScope,
            enter =
                fadeIn(
                    animationSpec =
                        tween(
                            durationMillis = 220,
                            delayMillis = 120,
                            easing = AllocationDecelerateEasing,
                        ),
                ),
            exit =
                fadeOut(
                    animationSpec =
                        tween(
                            durationMillis = 160,
                            easing = AllocationAccelerateEasing,
                        ),
                ),
            boundsTransform = AllocationBoundsTransform,
            resizeMode =
                SharedTransitionScope.ResizeMode.scaleToBounds(
                    contentScale = ContentScale.FillWidth,
                    alignment = Alignment.CenterStart,
                ),
            zIndexInOverlay = zIndexInOverlay,
            clipInOverlayDuringTransition = clipInOverlayDuringTransition,
        )
    }
}
