package com.yoke.gainful.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.yoke.gainful.common.extensions.formatSigned
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class ChartTooltipInsets(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

internal fun chartTooltipMaxSize(
    windowSize: IntSize,
    insets: ChartTooltipInsets,
    marginPx: Int,
): IntSize =
    IntSize(
        width = (windowSize.width - insets.left - insets.right - 2 * marginPx).coerceAtLeast(1),
        height = (windowSize.height - insets.top - insets.bottom - 2 * marginPx).coerceAtLeast(1),
    )

private data class TooltipCandidate(
    val left: Int,
    val top: Int,
    val priority: Int,
)

private data class ScoredTooltip(
    val candidate: TooltipCandidate,
    val coversAnchor: Boolean,
    val overlapCount: Int,
    val distance: Float,
)

/**
 * Places the tooltip next to the selected point, preferring candidates that do
 * not cover the anchor or the plotted points. The popup may leave the chart
 * bounds, but is always clamped to the safe screen area.
 */
internal fun chartTooltipPosition(
    anchorBounds: IntRect,
    anchor: Offset,
    popupSize: IntSize,
    windowSize: IntSize,
    insets: ChartTooltipInsets,
    gapPx: Int,
    marginPx: Int,
    protectedPoints: List<Offset> = emptyList(),
): IntOffset {
    val safeLeft = insets.left + marginPx
    val safeTop = insets.top + marginPx
    val safeRight = (windowSize.width - insets.right - marginPx).coerceAtLeast(safeLeft)
    val safeBottom = (windowSize.height - insets.bottom - marginPx).coerceAtLeast(safeTop)
    val maxLeft = (safeRight - popupSize.width).coerceAtLeast(safeLeft)
    val maxTop = (safeBottom - popupSize.height).coerceAtLeast(safeTop)

    val anchorX = anchorBounds.left + anchor.x.roundToInt()
    val anchorY = anchorBounds.top + anchor.y.roundToInt()
    val width = popupSize.width
    val height = popupSize.height

    val candidates =
        listOf(
            TooltipCandidate(anchorX - width / 2, anchorY - gapPx - height, priority = 0),
            TooltipCandidate(anchorX - width / 2, anchorY + gapPx, priority = 1),
            TooltipCandidate(anchorX + gapPx, anchorY - height / 2, priority = 2),
            TooltipCandidate(anchorX - gapPx - width, anchorY - height / 2, priority = 3),
            TooltipCandidate(anchorX + gapPx, anchorY - gapPx - height, priority = 4),
            TooltipCandidate(anchorX - gapPx - width, anchorY - gapPx - height, priority = 5),
            TooltipCandidate(anchorX + gapPx, anchorY + gapPx, priority = 6),
            TooltipCandidate(anchorX - gapPx - width, anchorY + gapPx, priority = 7),
        ).map { candidate ->
            candidate.copy(
                left = candidate.left.coerceIn(safeLeft, maxLeft),
                top = candidate.top.coerceIn(safeTop, maxTop),
            )
        }

    val anchorPoint = Offset(anchorX.toFloat(), anchorY.toFloat())
    val protectedScreenPoints =
        protectedPoints.map { point ->
            Offset(anchorBounds.left + point.x, anchorBounds.top + point.y)
        }
    val scored =
        candidates.map { candidate ->
            val rect =
                IntRect(
                    left = candidate.left,
                    top = candidate.top,
                    right = candidate.left + width,
                    bottom = candidate.top + height,
                )
            val coversAnchor = rect.containsPoint(anchorPoint)
            val overlapCount = protectedScreenPoints.count { rect.containsPoint(it) }
            val centerX = candidate.left + width / 2f
            val centerY = candidate.top + height / 2f
            val distance = abs(centerX - anchorX) + abs(centerY - anchorY)
            ScoredTooltip(
                candidate = candidate,
                coversAnchor = coversAnchor,
                overlapCount = overlapCount,
                distance = distance,
            )
        }

    val best =
        scored.minWithOrNull(
            compareBy<ScoredTooltip>(
                { it.coversAnchor },
                { it.overlapCount },
                { it.distance },
                { it.candidate.priority },
            ),
        )

    if (best != null && !best.coversAnchor) {
        return IntOffset(best.candidate.left, best.candidate.top)
    }

    // All nearby candidates would cover the selected point. Fall back to the
    // outside of the chart viewport so the point remains visible.
    val aboveTop = anchorBounds.top - gapPx - height
    val belowTop = anchorBounds.bottom + gapPx
    val fallbackLeft = (anchorX - width / 2).coerceIn(safeLeft, maxLeft)
    val fallbackTop =
        when {
            belowTop <= maxTop -> belowTop
            aboveTop >= safeTop -> aboveTop
            else -> best?.candidate?.top ?: safeTop
        }
    return IntOffset(fallbackLeft, fallbackTop.coerceIn(safeTop, maxTop))
}

private fun IntRect.containsPoint(point: Offset): Boolean =
    point.x >= left && point.x <= right && point.y >= top && point.y <= bottom

private class ChartTooltipPositionProvider(
    private val anchor: Offset,
    private val insets: ChartTooltipInsets,
    private val gapPx: Int,
    private val marginPx: Int,
    private val protectedPoints: List<Offset>,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset =
        chartTooltipPosition(
            anchorBounds = anchorBounds,
            anchor = anchor,
            popupSize = popupContentSize,
            windowSize = windowSize,
            insets = insets,
            gapPx = gapPx,
            marginPx = marginPx,
            protectedPoints = protectedPoints,
        )
}

@Composable
internal fun ChartTooltipPopup(
    anchor: Offset,
    onDismiss: () -> Unit,
    protectedPoints: List<Offset> = emptyList(),
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val gapPx = with(density) { 12.dp.roundToPx() }
    val marginPx = with(density) { 8.dp.roundToPx() }
    val safeDrawing = WindowInsets.safeDrawing
    val insets =
        ChartTooltipInsets(
            left = safeDrawing.getLeft(density, layoutDirection),
            top = safeDrawing.getTop(density),
            right = safeDrawing.getRight(density, layoutDirection),
            bottom = safeDrawing.getBottom(density),
        )
    val maxSize = chartTooltipMaxSize(LocalWindowInfo.current.containerSize, insets, marginPx)
    val provider =
        remember(anchor, insets, gapPx, marginPx, protectedPoints) {
            ChartTooltipPositionProvider(
                anchor = anchor,
                insets = insets,
                gapPx = gapPx,
                marginPx = marginPx,
                protectedPoints = protectedPoints,
            )
        }

    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismiss,
        properties =
            PopupProperties(
                focusable = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = true,
                clippingEnabled = false,
                usePlatformDefaultWidth = false,
            ),
    ) {
        Box(
            modifier =
                Modifier.sizeIn(
                    maxWidth = with(density) { maxSize.width.toDp() },
                    maxHeight = with(density) { maxSize.height.toDp() },
                ),
        ) {
            content()
        }
    }
}

@Composable
internal fun ChartTooltipShell(
    width: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .width(width)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                    MaterialTheme.shapes.medium,
                )
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
        content = content,
    )
}

@Composable
internal fun ChartTooltipHeader(
    date: String,
    changePercent: Double,
) {
    val changeColor = if (changePercent >= 0) gainColor else lossColor
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = date,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "${changePercent.formatSigned()}%",
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            color = changeColor,
        )
    }
}

@Composable
internal fun ChartTooltipClose(value: String) {
    Text(
        text = value,
        fontSize = 17.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
internal fun ChartTooltipRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
internal fun ChartTooltipCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 8.sp,
            lineHeight = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
