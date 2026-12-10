package com.yoke.gainful.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.theme.Border
import kotlin.math.abs

/**
 * Compact zero-centered sparkline for a series of daily PnL values.
 *
 * The line is normalized around zero so positive and negative days are visually comparable.
 * The color follows the sum of the series. Fewer than two points renders nothing.
 */
@Composable
fun PnlSparkline(
    values: List<Double>,
    modifier: Modifier = Modifier,
    positiveColor: Color = gainColor,
    negativeColor: Color = lossColor,
) {
    if (values.size < 2) return

    val color = if (values.sum() >= 0) positiveColor else negativeColor
    val maxAbs = values.maxOf { abs(it) }.coerceAtLeast(1e-6)

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas

        val mid = height / 2f
        val padding = 2.dp.toPx()
        val step = width / (values.size - 1)
        val points =
            values.mapIndexed { index, value ->
                val y = mid - (value / maxAbs * (mid - padding)).toFloat()
                Offset(index * step, y.coerceIn(padding, height - padding))
            }

        val minValue = values.min()
        val maxValue = values.max()
        val valueRange = maxValue - minValue
        val baselineDistance =
            when {
                0.0 < minValue -> minValue
                0.0 > maxValue -> -maxValue
                else -> 0.0
            }
        val baselineNearData =
            0.0 in minValue..maxValue || (valueRange > 0.0 && baselineDistance / valueRange <= 0.05)

        if (baselineNearData) {
            drawLine(
                color = Border.copy(alpha = 0.35f),
                start = Offset(0f, mid),
                end = Offset(width, mid),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx())),
            )
        }

        val path =
            Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { point -> lineTo(point.x, point.y) }
            }

        drawPath(
            path = path,
            color = color,
            style =
                Stroke(
                    width = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
        )
    }
}
