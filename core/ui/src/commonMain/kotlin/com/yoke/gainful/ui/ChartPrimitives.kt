package com.yoke.gainful.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.designsystem.theme.Gold
import kotlinx.datetime.LocalDate

internal fun chartAxisDecimals(range: Double): Int =
    when {
        range >= 100.0 -> 0
        range >= 10.0 -> 1
        else -> 2
    }

internal fun chartSpanDays(
    first: String,
    last: String,
): Long =
    runCatching {
        LocalDate.parse(last.take(10)).toEpochDays() - LocalDate.parse(first.take(10)).toEpochDays()
    }.getOrDefault(0L).coerceAtLeast(1L)

internal data class ChartProgress(
    val thumbWidth: Float,
    val thumbLeft: Float,
)

internal fun chartProgress(
    visibleCount: Int,
    totalCount: Int,
    pan: Float,
    maxPan: Float,
    trackWidth: Float,
    minThumbWidth: Float,
): ChartProgress {
    if (totalCount <= 0 || trackWidth <= 0f) return ChartProgress(0f, 0f)
    val safeVisible = visibleCount.coerceIn(0, totalCount)
    val fraction = safeVisible.toFloat() / totalCount
    val thumbWidth = (trackWidth * fraction).coerceAtLeast(minThumbWidth).coerceAtMost(trackWidth)
    val progress = if (maxPan > 0f) (pan / maxPan).coerceIn(0f, 1f) else 0f
    return ChartProgress(
        thumbWidth = thumbWidth,
        thumbLeft = (trackWidth - thumbWidth) * progress,
    )
}

internal fun DrawScope.drawChartProgressRail(
    left: Float,
    right: Float,
    y: Float,
    progress: ChartProgress,
    trackColor: Color = Color.White.copy(alpha = 0.06f),
    thumbColor: Color = Gold.copy(alpha = 0.38f),
    height: Float = 2.dp.toPx(),
    cornerRadius: Float = 1.dp.toPx(),
) {
    val width = (right - left).coerceAtLeast(0f)
    if (width <= 0f) return
    val radius = CornerRadius(cornerRadius, cornerRadius)
    drawRoundRect(
        color = trackColor,
        topLeft = Offset(left, y),
        size = Size(width, height),
        cornerRadius = radius,
    )
    val thumbWidth = progress.thumbWidth.coerceIn(0f, width)
    if (thumbWidth <= 0f) return
    drawRoundRect(
        color = thumbColor,
        topLeft = Offset(left + progress.thumbLeft.coerceIn(0f, width - thumbWidth), y),
        size = Size(thumbWidth, height),
        cornerRadius = radius,
    )
}

internal fun DrawScope.drawPriceGrid(
    plotLeft: Float,
    plotTop: Float,
    plotWidth: Float,
    plotHeight: Float,
    yMin: Double,
    yMax: Double,
    axisLabelRight: Float,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
    gridColor: Color = Color.White.copy(alpha = 0.045f),
    hairlineWidth: Float = 1f,
) {
    val range = (yMax - yMin).coerceAtLeast(0.0001)
    val decimals = chartAxisDecimals(range)
    for (index in 0..3) {
        val fraction = index / 3f
        val y = plotTop + plotHeight * fraction
        drawLine(
            color = gridColor,
            start = Offset(plotLeft, y),
            end = Offset(plotLeft + plotWidth, y),
            strokeWidth = hairlineWidth,
        )
        val value = yMax - range * fraction
        val measured = textMeasurer.measure(value.formatLocalized(decimals), labelStyle)
        drawText(
            measured,
            topLeft = Offset(axisLabelRight - measured.size.width, y - measured.size.height / 2f),
        )
    }
}
