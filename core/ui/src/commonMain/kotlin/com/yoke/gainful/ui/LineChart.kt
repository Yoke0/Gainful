package com.yoke.gainful.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.theme.GainfulTheme
import com.yoke.gainful.designsystem.theme.WhiteAlpha3

/**
 * Trend line weight in dp. Clamped to at least one physical pixel inside the canvas, so it stays
 * crisp on 1x desktop displays instead of collapsing into a blurry sub-pixel stroke.
 */
private val TrendLineWidth = 0.75.dp

/** Grid/baseline hairline weight, also clamped to one physical pixel. */
private val HairlineWidth = 0.5.dp

@Composable
fun LineChart(
    data: List<Pair<Float, Float>>,
    modifier: Modifier = Modifier,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    showBaseline: Boolean = false,
    baselineY: Float = 0f,
    baselineColor: Color = Color.Unspecified,
    showGridLines: Boolean = false,
    gradientFill: Boolean = false,
) {
    if (data.size < 2) return

    val axis = calculateLineChartAxis(data.map { it.second }, showBaseline, baselineY)

    Spacer(
        modifier =
            modifier
                .fillMaxWidth()
                .clipToBounds()
                // Build the size-dependent paths, brush and dash effect once per size/data change
                // instead of allocating them on every draw frame.
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val padTop = 10f
                    val padBottom = 10f
                    val chartH = h - padTop - padBottom
                    val trendStroke = TrendLineWidth.toPx().coerceAtLeast(1f)
                    val hairlineStroke = HairlineWidth.toPx().coerceAtLeast(1f)

                    val linePath = Path()
                    val fillPath = Path()
                    val stepX = w / (data.size - 1).toFloat()

                    data.forEachIndexed { index, (_, yValue) ->
                        val x = index * stepX
                        val normalized = axis.normalize(yValue)
                        val y = padTop + chartH * (1f - normalized)

                        if (index == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }

                    val fillBrush =
                        if (gradientFill) {
                            fillPath.lineTo(w, h)
                            fillPath.close()
                            Brush.verticalGradient(
                                colors =
                                    listOf(
                                        lineColor.copy(alpha = 0.45f),
                                        lineColor.copy(alpha = 0.12f),
                                        lineColor.copy(alpha = 0.02f),
                                    ),
                                startY = 0f,
                                endY = h,
                            )
                        } else {
                            null
                        }

                    val normalizedBaseline = if (axis.includesBaseline) axis.normalize(baselineY) else 0f
                    val baselineScreenY = padTop + chartH * (1f - normalizedBaseline)
                    val resolvedBaselineColor = if (baselineColor != Color.Unspecified) baselineColor else lineColor
                    val dashLen = (w / 40f).coerceIn(4f, 12f)
                    val baselineEffect =
                        if (axis.includesBaseline) {
                            PathEffect.dashPathEffect(floatArrayOf(dashLen, dashLen * 0.8f))
                        } else {
                            null
                        }

                    onDrawBehind {
                        if (showGridLines) {
                            for (i in 0..2) {
                                val y = padTop + chartH * i / 2f
                                drawLine(
                                    color = WhiteAlpha3,
                                    start = Offset(0f, y),
                                    end = Offset(w, y),
                                    strokeWidth = hairlineStroke,
                                )
                            }
                        }

                        if (axis.includesBaseline && baselineEffect != null) {
                            // The baseline is part of the actual axis range, not clamped to an edge.
                            drawLine(
                                color = resolvedBaselineColor,
                                start = Offset(0f, baselineScreenY),
                                end = Offset(w, baselineScreenY),
                                strokeWidth = hairlineStroke,
                                pathEffect = baselineEffect,
                            )
                        }

                        if (fillBrush != null) {
                            drawPath(path = fillPath, brush = fillBrush)
                        }

                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style =
                                Stroke(
                                    width = trendStroke,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                        )
                    }
                },
    )
}

@Preview(name = "Basic")
@Composable
private fun LineChartBasicPreview() {
    val data = listOf(10f, 15f, 8f, 20f, 12f, 18f, 25f, 14f).mapIndexed { i, v -> i.toFloat() to v }
    GainfulTheme {
        Column(
            modifier = Modifier.padding(16.dp).background(MaterialTheme.colorScheme.background),
        ) {
            LineChart(
                data = data,
                modifier = Modifier.fillMaxWidth().aspectRatio(2.4f),
            )
        }
    }
}

@Preview(name = "With Baseline")
@Composable
private fun LineChartBaselinePreview() {
    val data = listOf(-5f, 3f, -2f, 8f, 1f, -3f, 6f, -1f).mapIndexed { i, v -> i.toFloat() to v }
    GainfulTheme {
        Column(
            modifier = Modifier.padding(16.dp).background(MaterialTheme.colorScheme.background),
        ) {
            LineChart(
                data = data,
                modifier = Modifier.fillMaxWidth().aspectRatio(2.4f),
                showBaseline = true,
                baselineY = 0f,
            )
        }
    }
}

@Preview(name = "With Grid Lines & Gradient")
@Composable
private fun LineChartGridAndGradientPreview() {
    val data = listOf(100f, 110f, 95f, 120f, 105f, 130f, 115f, 140f, 125f).mapIndexed { i, v -> i.toFloat() to v }
    GainfulTheme {
        Column(
            modifier = Modifier.padding(16.dp).background(MaterialTheme.colorScheme.background),
        ) {
            LineChart(
                data = data,
                modifier = Modifier.fillMaxWidth().aspectRatio(2.4f),
                showGridLines = true,
                gradientFill = true,
            )
        }
    }
}

@Preview(name = "Red Line With Baseline")
@Composable
private fun LineChartRedBaselinePreview() {
    val data = listOf(-8f, -3f, 2f, -5f, 4f, -1f, 6f, -2f, 3f).mapIndexed { i, v -> i.toFloat() to v }
    GainfulTheme {
        Column(
            modifier = Modifier.padding(16.dp).background(MaterialTheme.colorScheme.background),
        ) {
            LineChart(
                data = data,
                modifier = Modifier.fillMaxWidth().aspectRatio(2.4f),
                lineColor = MaterialTheme.colorScheme.error,
                showBaseline = true,
                baselineY = 0f,
                showGridLines = true,
                gradientFill = true,
            )
        }
    }
}
