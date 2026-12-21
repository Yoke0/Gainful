package com.yoke.gainful.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatCompact
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.designsystem.theme.Blue
import com.yoke.gainful.designsystem.theme.GainfulTheme
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldLight
import com.yoke.gainful.designsystem.theme.Purple
import com.yoke.gainful.model.KLine
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.kline_high
import gainful.core.ui.generated.resources.kline_low
import gainful.core.ui.generated.resources.kline_open
import gainful.core.ui.generated.resources.kline_turnover
import gainful.core.ui.generated.resources.kline_turnover_rate
import gainful.core.ui.generated.resources.kline_volume
import gainful.core.ui.generated.resources.kline_volume_format
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

private val CandleSlotWidth = 9.5.dp
private val CandleBodyWidth = 6.dp
private val PlotPadLeft = 6.dp
private val PlotPadRight = 42.dp
private val PlotPadTop = 16.dp
private val PlotPadBottom = 22.dp
private val VolumeGap = 4.dp
private val DateAreaHeight = 18.dp
private val ProgressRailBottomInset = 4.dp
private val MinProgressThumbWidth = 16.dp
private const val VOLUME_RATIO = 0.18f

private data class KLineMaConfig(
    val period: Int,
    val color: Color,
    val strokeWidth: Float = 1.2f,
)

private val maConfigs =
    listOf(
        KLineMaConfig(5, Gold, 1.4f),
        KLineMaConfig(10, Blue, 1.2f),
        KLineMaConfig(20, Purple, 1.2f),
    )

@Immutable
data class KLineLegend(
    val ma5: Double? = null,
    val ma10: Double? = null,
    val ma20: Double? = null,
)

private data class KLinePriceRange(
    val min: Double,
    val max: Double,
)

private data class KLinePlot(
    val left: Float,
    val top: Float,
    val width: Float,
    val priceHeight: Float,
    val volumeTop: Float,
    val volumeHeight: Float,
    val progressY: Float,
) {
    fun x(
        index: Int,
        scrollOffset: Float,
        candleSlot: Float,
    ): Float = left + index * candleSlot - scrollOffset + candleSlot / 2f

    fun y(
        value: Double,
        yMin: Double,
        yMax: Double,
    ): Float {
        val range = (yMax - yMin).takeIf { it > 0.0 } ?: 1.0
        return top + (1.0 - (value - yMin) / range).toFloat() * priceHeight
    }
}

internal fun kLineMaxScroll(
    candleCount: Int,
    candleSlot: Float,
    plotWidth: Float,
): Float = (candleCount * candleSlot - plotWidth).coerceAtLeast(0f)

/** Uses the same center-to-candle transform for drawing, stats and selection. */
internal fun kLineVisibleIndices(
    scrollOffset: Float,
    plotWidth: Float,
    candleSlot: Float,
    candleCount: Int,
): IntRange {
    if (candleCount <= 0 || plotWidth <= 0f || candleSlot <= 0f) return IntRange.EMPTY
    val first = ceil((scrollOffset - candleSlot / 2f) / candleSlot).toInt().coerceIn(0, candleCount - 1)
    val last = floor((scrollOffset + plotWidth - candleSlot / 2f) / candleSlot).toInt().coerceIn(first, candleCount - 1)
    return first..last
}

/** Retains neighboring segments at viewport edges without walking the full history. */
internal fun kLineMaDrawIndices(
    visibleIndices: IntRange,
    candleCount: Int,
): IntRange {
    if (visibleIndices.isEmpty() || candleCount <= 0) return IntRange.EMPTY
    val first = (visibleIndices.first - 1).coerceIn(0, candleCount - 1)
    val last = (visibleIndices.last + 1).coerceIn(first, candleCount - 1)
    return first..last
}

internal fun kLineLegendAt(
    maDataList: List<List<Double?>>,
    index: Int,
): KLineLegend =
    KLineLegend(
        ma5 = maDataList.getOrNull(0)?.getOrNull(index),
        ma10 = maDataList.getOrNull(1)?.getOrNull(index),
        ma20 = maDataList.getOrNull(2)?.getOrNull(index),
    )

internal fun kLineSingleLabelLeft(
    center: Float,
    labelWidth: Float,
    plotLeft: Float,
    plotWidth: Float,
): Float = (center - labelWidth / 2f).coerceIn(plotLeft, (plotLeft + plotWidth - labelWidth).coerceAtLeast(plotLeft))

@Composable
fun KLineChart(
    kLines: List<KLine>,
    modifier: Modifier = Modifier,
    plotHeight: Dp = 280.dp,
) {
    if (kLines.isEmpty()) return

    // Read the size during composition instead of writing it back from `onSizeChanged`, which
    // would recompose the whole chart after the first layout pass.
    BoxWithConstraints(modifier = modifier) {
        val viewportWidth = constraints.maxWidth.toFloat()
        KLineChartContent(
            kLines = kLines,
            viewportWidth = viewportWidth,
            plotHeight = plotHeight,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun KLineChartContent(
    kLines: List<KLine>,
    viewportWidth: Float,
    plotHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val viewportHeight = with(density) { plotHeight.toPx() }
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val candleSlot = with(density) { CandleSlotWidth.toPx() }
    val candleBody = with(density) { CandleBodyWidth.toPx() }
    val plotLeft = with(density) { PlotPadLeft.toPx() }
    val plotRight = with(density) { PlotPadRight.toPx() }
    val plotTop = with(density) { PlotPadTop.toPx() }
    val plotBottom = with(density) { PlotPadBottom.toPx() }
    val volumeGap = with(density) { VolumeGap.toPx() }
    val dateAreaHeight = with(density) { DateAreaHeight.toPx() }
    val progressBottomInset = with(density) { ProgressRailBottomInset.toPx() }
    val minProgressThumb = with(density) { MinProgressThumbWidth.toPx() }

    var selectedIndex by remember(kLines) { mutableStateOf<Int?>(null) }
    var scrollOffset by remember { mutableFloatStateOf(0f) }
    var initializedScroll by remember(kLines) { mutableStateOf(false) }

    val textMeasurer = rememberTextMeasurer()
    val labelTextStyle = TextStyle(fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val totalCandleCount = kLines.size
    val currentGainColor = gainColor
    val currentLossColor = lossColor
    val surfaceColor = MaterialTheme.colorScheme.surface

    val maDataList =
        remember(kLines) {
            maConfigs.map { config ->
                calculateMA(kLines, config.period)
            }
        }

    val plotWidth = (viewportWidth - plotLeft - plotRight).coerceAtLeast(1f)
    val maxScroll = kLineMaxScroll(totalCandleCount, candleSlot, plotWidth)
    // Derived so panning invalidates the draw phase per pixel but only invalidates composition
    // when the visible candle range actually changes.
    val visibleIndices by
        remember(kLines, plotWidth, candleSlot, viewportWidth, totalCandleCount) {
            derivedStateOf {
                if (viewportWidth <= 0f) {
                    IntRange.EMPTY
                } else {
                    kLineVisibleIndices(scrollOffset, plotWidth, candleSlot, totalCandleCount)
                }
            }
        }

    val priceRange by
        remember(kLines, maDataList) {
            derivedStateOf {
                val visible = visibleIndices
                if (visible.isEmpty()) {
                    KLinePriceRange(0.0, 1.0)
                } else {
                    var min = Double.MAX_VALUE
                    var max = -Double.MAX_VALUE
                    for (index in visible) {
                        val candle = kLines[index]
                        min = minOf(min, candle.low)
                        max = maxOf(max, candle.high)
                    }
                    maDataList.forEach { ma ->
                        for (index in visible) {
                            val value = ma[index] ?: continue
                            min = minOf(min, value)
                            max = maxOf(max, value)
                        }
                    }
                    val span = (max - min).coerceAtLeast(0.0001)
                    val padding = span * 0.05
                    KLinePriceRange(min - padding, max + padding)
                }
            }
        }

    val plot =
        if (viewportWidth > 0f && viewportHeight > 0f) {
            val totalPlotHeight = (viewportHeight - plotTop - plotBottom).coerceAtLeast(1f)
            val volumeHeight = totalPlotHeight * VOLUME_RATIO
            val priceHeight = (totalPlotHeight - volumeHeight - volumeGap - dateAreaHeight).coerceAtLeast(1f)
            KLinePlot(
                left = plotLeft,
                top = plotTop,
                width = plotWidth,
                priceHeight = priceHeight,
                volumeTop = plotTop + priceHeight + volumeGap,
                volumeHeight = volumeHeight,
                progressY = viewportHeight - progressBottomInset,
            )
        } else {
            null
        }

    val visibleStats =
        remember(kLines, visibleIndices, initializedScroll) {
            if (!initializedScroll || visibleIndices.isEmpty()) {
                null
            } else {
                val firstClose = kLines[visibleIndices.first].close
                val lastClose = kLines[visibleIndices.last].close
                ChartRangeStats(
                    changePercent = if (firstClose > 0.0) (lastClose - firstClose) / firstClose * 100 else 0.0,
                    high = visibleIndices.maxOf { kLines[it].high },
                    low = visibleIndices.minOf { kLines[it].low },
                )
            }
        }
    val legendIndex =
        if (initializedScroll) {
            selectedIndex?.takeIf { it in 0 until totalCandleCount } ?: visibleIndices.lastOrNull()
        } else {
            null
        }
    val legend =
        remember(maDataList, legendIndex) {
            legendIndex?.let { kLineLegendAt(maDataList, it) } ?: KLineLegend()
        }

    LaunchedEffect(kLines) {
        selectedIndex = null
        scrollOffset = 0f
    }
    LaunchedEffect(kLines, viewportWidth) {
        if (viewportWidth <= 0f) return@LaunchedEffect
        val width = (viewportWidth - plotLeft - plotRight).coerceAtLeast(1f)
        val max = kLineMaxScroll(totalCandleCount, candleSlot, width)
        if (!initializedScroll) {
            scrollOffset = max
            initializedScroll = true
        } else {
            scrollOffset = scrollOffset.coerceIn(0f, max)
        }
    }
    LaunchedEffect(visibleIndices) {
        val selected = selectedIndex
        if (selected != null && selected !in visibleIndices) {
            selectedIndex = null
        }
    }

    fun indexAt(x: Float): Int? {
        if (totalCandleCount <= 0 || candleSlot <= 0f) return null
        val index = floor((x + scrollOffset - plotLeft) / candleSlot).toInt()
        if (index !in 0 until totalCandleCount) return null
        val visible = kLineVisibleIndices(scrollOffset, plotWidth, candleSlot, totalCandleCount)
        return index.takeIf { it in visible }
    }

    val selected = selectedIndex
    val selectedCandle = selected?.let(kLines::getOrNull)
    val selectedAnchor =
        if (selected != null && selectedCandle != null && selected in visibleIndices && plot != null) {
            Offset(
                plot.x(selected, scrollOffset, candleSlot),
                plot.y(selectedCandle.close, priceRange.min, priceRange.max),
            )
        } else {
            null
        }
    Column(modifier = modifier) {
        if (initializedScroll) {
            val stats = visibleStats
            if (stats != null) {
                ChartRangeStatsRow(stats)
            } else {
                Spacer(modifier = Modifier.height(ChartIndicatorRowHeight))
            }
            Spacer(modifier = Modifier.height(ChartHeaderGap))
            KLineLegendRow(legend = legend)
            Spacer(modifier = Modifier.height(ChartHeaderGap))
        } else {
            Spacer(modifier = Modifier.height(ChartHeaderHeight))
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(plotHeight)
                    .pointerInput(kLines, candleSlot, plotLeft, plotWidth, totalCandleCount) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var lastX = down.position.x
                            var lastY = down.position.y
                            var totalDx = 0f
                            var totalDy = 0f
                            var dragging = false
                            var cancelled = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val dx = change.position.x - lastX
                                val dy = change.position.y - lastY
                                lastX = change.position.x
                                lastY = change.position.y
                                totalDx += dx
                                totalDy += dy

                                if (!dragging && abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)) {
                                    dragging = true
                                    selectedIndex = null
                                }
                                if (!dragging && abs(totalDy) > touchSlop) {
                                    cancelled = true
                                    break
                                }
                                if (dragging) {
                                    val max = kLineMaxScroll(totalCandleCount, candleSlot, plotWidth)
                                    scrollOffset = (scrollOffset - dx).coerceIn(0f, max)
                                    change.consume()
                                }
                            }

                            if (!dragging && !cancelled) {
                                selectedIndex = indexAt(down.position.x)
                            }
                        }
                    }
                    .pointerInput(kLines, candleSlot, plotLeft, plotWidth, totalCandleCount) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Move -> {
                                        val change = event.changes.firstOrNull() ?: continue
                                        if (change.pressed) continue
                                        selectedIndex = indexAt(change.position.x)
                                    }

                                    PointerEventType.Exit -> {
                                        selectedIndex = null
                                    }
                                }
                            }
                        }
                    },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val currentPlot = plot ?: return@Canvas
                if (visibleIndices.isEmpty()) return@Canvas

                val xOf = { index: Int -> currentPlot.x(index, scrollOffset, candleSlot) }
                val yOf = { value: Double -> currentPlot.y(value, priceRange.min, priceRange.max) }
                val axisLabelRight = size.width - 2.dp.toPx()

                drawPriceGrid(
                    plotLeft = currentPlot.left,
                    plotTop = currentPlot.top,
                    plotWidth = currentPlot.width,
                    plotHeight = currentPlot.priceHeight,
                    yMin = priceRange.min,
                    yMax = priceRange.max,
                    axisLabelRight = axisLabelRight,
                    textMeasurer = textMeasurer,
                    labelStyle = labelTextStyle,
                )

                clipRect(
                    left = currentPlot.left,
                    top = currentPlot.top,
                    right = currentPlot.left + currentPlot.width,
                    bottom = currentPlot.top + currentPlot.priceHeight,
                ) {
                    maConfigs.forEachIndexed { index, config ->
                        drawMALine(
                            maData = maDataList[index],
                            color = config.color,
                            strokeWidth = config.strokeWidth,
                            xOf = xOf,
                            yOf = yOf,
                            visibleIndices = visibleIndices,
                        )
                    }
                }

                for (index in visibleIndices) {
                    val candle = kLines[index]
                    val x = xOf(index)
                    if (x > -candleSlot && x < size.width + candleSlot) {
                        drawCandle(
                            xc = x,
                            candle = candle,
                            bodyWidth = candleBody,
                            toY = yOf,
                            gainColor = currentGainColor,
                            lossColor = currentLossColor,
                        )
                    }
                }

                var maxVolume = 1L
                for (index in visibleIndices) {
                    maxVolume = maxOf(maxVolume, kLines[index].volume)
                }
                for (index in visibleIndices) {
                    val candle = kLines[index]
                    val x = xOf(index)
                    if (x <= -candleSlot || x >= size.width + candleSlot) continue
                    val isGain = candle.close >= candle.open
                    val barHeight = (candle.volume.toFloat() / maxVolume) * currentPlot.volumeHeight
                    val color = if (isGain) currentGainColor.copy(alpha = 0.4f) else currentLossColor.copy(alpha = 0.4f)
                    drawRect(
                        color = color,
                        topLeft = Offset(x - candleBody / 2f, currentPlot.volumeTop + currentPlot.volumeHeight - barHeight),
                        size = Size(candleBody, barHeight),
                    )
                }

                drawKLineXLabels(
                    kLines = kLines,
                    visibleIndices = visibleIndices,
                    plot = currentPlot,
                    scrollOffset = scrollOffset,
                    candleSlot = candleSlot,
                    height = size.height,
                    bottomPadding = plotBottom,
                    textMeasurer = textMeasurer,
                    labelStyle = labelTextStyle,
                )

                val progress =
                    chartProgress(
                        visibleCount = visibleIndices.count(),
                        totalCount = totalCandleCount,
                        pan = scrollOffset,
                        maxPan = maxScroll,
                        trackWidth = currentPlot.width,
                        minThumbWidth = minProgressThumb,
                    )
                drawChartProgressRail(
                    left = currentPlot.left,
                    right = currentPlot.left + currentPlot.width,
                    y = currentPlot.progressY,
                    progress = progress,
                )

                val selected = selectedIndex
                if (selected != null && selected in visibleIndices) {
                    val candle = kLines[selected]
                    val x = xOf(selected)
                    val y = yOf(candle.close)
                    drawCandle(
                        xc = x,
                        candle = candle,
                        bodyWidth = candleBody,
                        toY = yOf,
                        gainColor = currentGainColor,
                        lossColor = currentLossColor,
                        strokeWidth = 1.6.dp.toPx(),
                    )
                    drawLine(
                        color = Gold.copy(alpha = 0.48f),
                        start = Offset(x, currentPlot.top),
                        end = Offset(x, currentPlot.volumeTop + currentPlot.volumeHeight),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f)),
                    )
                    drawCircle(
                        color = GoldLight,
                        radius = 3.4.dp.toPx(),
                        center = Offset(x, y),
                    )
                    drawCircle(
                        color = surfaceColor,
                        radius = 3.4.dp.toPx(),
                        center = Offset(x, y),
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }

            val anchor = selectedAnchor
            if (selectedCandle != null && anchor != null) {
                // Only built while the tooltip is visible: panning clears the selection, so the
                // visible candles are never walked on drag frames.
                val protectedPoints =
                    remember(kLines, visibleIndices, plot, priceRange, maDataList, scrollOffset, candleSlot) {
                        if (plot == null) {
                            emptyList()
                        } else {
                            buildList {
                                for (index in visibleIndices) {
                                    val candle = kLines[index]
                                    val x = plot.x(index, scrollOffset, candleSlot)
                                    add(Offset(x, plot.y(candle.high, priceRange.min, priceRange.max)))
                                    add(Offset(x, plot.y(candle.close, priceRange.min, priceRange.max)))
                                    add(Offset(x, plot.y(candle.low, priceRange.min, priceRange.max)))
                                }
                                maDataList.forEach { ma ->
                                    for (index in visibleIndices) {
                                        val value = ma[index] ?: continue
                                        add(
                                            Offset(
                                                plot.x(index, scrollOffset, candleSlot),
                                                plot.y(value, priceRange.min, priceRange.max),
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                ChartTooltipPopup(
                    anchor = anchor,
                    onDismiss = { selectedIndex = null },
                    protectedPoints = protectedPoints,
                ) {
                    KLineTooltip(candle = selectedCandle)
                }
            }
        }
    }
}

@Composable
private fun KLineLegendRow(legend: KLineLegend) {
    Row(
        modifier = Modifier.fillMaxWidth().height(ChartIndicatorRowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KLineLegendItem(label = "MA5", value = legend.ma5, color = Gold)
        KLineLegendItem(label = "MA10", value = legend.ma10, color = Blue)
        KLineLegendItem(label = "MA20", value = legend.ma20, color = Purple)
    }
}

@Composable
private fun KLineLegendItem(
    label: String,
    value: Double?,
    color: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .width(9.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color),
        )
        Text(
            text = label,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = color,
        )
        Text(
            text = value?.formatLocalized(2) ?: "--",
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun DrawScope.drawCandle(
    xc: Float,
    candle: KLine,
    bodyWidth: Float,
    toY: (Double) -> Float,
    gainColor: Color,
    lossColor: Color,
    strokeWidth: Float = 1.2f,
) {
    val isGain = candle.close >= candle.open
    val color = if (isGain) gainColor else lossColor

    drawLine(
        color = color,
        start = Offset(xc, toY(candle.high)),
        end = Offset(xc, toY(candle.low)),
        strokeWidth = strokeWidth,
    )

    val bodyTop = toY(maxOf(candle.open, candle.close))
    val bodyBottom = toY(minOf(candle.open, candle.close))
    val bodyHeight = (bodyBottom - bodyTop).coerceAtLeast(1f)
    drawRect(
        color = color,
        topLeft = Offset(xc - bodyWidth / 2f, bodyTop),
        size = Size(bodyWidth, bodyHeight),
    )
}

private fun DrawScope.drawMALine(
    maData: List<Double?>,
    color: Color,
    strokeWidth: Float,
    xOf: (Int) -> Float,
    yOf: (Double) -> Float,
    visibleIndices: IntRange,
) {
    var previousX = 0f
    var previousY = 0f
    var hasPrevious = false
    for (index in kLineMaDrawIndices(visibleIndices, maData.size)) {
        val value = maData[index]
        if (value == null) {
            hasPrevious = false
            continue
        }
        val x = xOf(index)
        val y = yOf(value)
        if (hasPrevious) {
            drawLine(
                color = color,
                start = Offset(previousX, previousY),
                end = Offset(x, y),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
        }
        previousX = x
        previousY = y
        hasPrevious = true
    }
}

private fun DrawScope.drawKLineXLabels(
    kLines: List<KLine>,
    visibleIndices: IntRange,
    plot: KLinePlot,
    scrollOffset: Float,
    candleSlot: Float,
    height: Float,
    bottomPadding: Float,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
) {
    if (visibleIndices.isEmpty()) return
    val isMinute = kLines[visibleIndices.first].date.contains(' ')
    val spanDays =
        if (isMinute) {
            1L
        } else {
            chartSpanDays(kLines[visibleIndices.first].date, kLines[visibleIndices.last].date)
        }
    val labelFor = { date: String ->
        if (isMinute) {
            date.takeLast(5)
        } else {
            formatDayAxisLabel(date, spanDays)
        }
    }

    val count = visibleIndices.count()
    val tickCount = minOf(6, count)
    val candidates = mutableListOf<Pair<Float, Int>>()
    if (tickCount == 1) {
        val index = visibleIndices.first
        val text = labelFor(kLines[index].date)
        val width = textMeasurer.measure(text, labelStyle).size.width.toFloat()
        val left = kLineSingleLabelLeft(plot.x(index, scrollOffset, candleSlot), width, plot.left, plot.width)
        candidates.add(left to index)
    } else {
        for (tick in 0 until tickCount) {
            val index = visibleIndices.first + ((tick * (count - 1)) / (tickCount - 1))
            val text = labelFor(kLines[index].date)
            val width = textMeasurer.measure(text, labelStyle).size.width.toFloat()
            val center = plot.x(index, scrollOffset, candleSlot)
            val left =
                when (tick) {
                    0 -> center
                    tickCount - 1 -> center - width
                    else -> center - width / 2f
                }
            candidates.add(left to index)
        }
    }

    val kept = mutableListOf<Pair<Float, Int>>()
    for (index in candidates.indices.reversed()) {
        val candidate = candidates[index]
        val text = labelFor(kLines[candidate.second].date)
        val width = textMeasurer.measure(text, labelStyle).size.width.toFloat()
        if (candidate.first < plot.left || candidate.first + width > plot.left + plot.width + 2f) continue
        if (kept.isNotEmpty() && kept.first().first - (candidate.first + width) < 4f) continue
        kept.add(0, candidate)
    }

    val labelY = height - bottomPadding + 4.dp.toPx()
    kept.forEach { (left, index) ->
        val text = labelFor(kLines[index].date)
        val measured = textMeasurer.measure(text, labelStyle)
        drawText(measured, topLeft = Offset(left, labelY))
    }
}

@Composable
private fun KLineTooltip(candle: KLine) {
    ChartTooltipShell(width = 220.dp) {
        ChartTooltipHeader(date = candle.date, changePercent = candle.changePercent)
        Spacer(modifier = Modifier.height(4.dp))
        ChartTooltipClose(value = candle.close.formatLocalized())
        Spacer(modifier = Modifier.height(6.dp))
        ChartTooltipRow {
            ChartTooltipCell(
                label = stringResource(Res.string.kline_open),
                value = candle.open.formatLocalized(2),
                modifier = Modifier.weight(1f),
            )
            ChartTooltipCell(
                label = stringResource(Res.string.kline_high),
                value = candle.high.formatLocalized(2),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        ChartTooltipRow {
            ChartTooltipCell(
                label = stringResource(Res.string.kline_low),
                value = candle.low.formatLocalized(2),
                modifier = Modifier.weight(1f),
            )
            ChartTooltipCell(
                label = stringResource(Res.string.kline_volume),
                value = stringResource(Res.string.kline_volume_format, candle.volume.toDouble().formatCompact(2)),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        ChartTooltipRow {
            ChartTooltipCell(
                label = stringResource(Res.string.kline_turnover),
                value = candle.turnover.formatCompact(2),
                modifier = Modifier.weight(1f),
            )
            ChartTooltipCell(
                label = stringResource(Res.string.kline_turnover_rate),
                value = "${candle.turnoverRate.formatLocalized(2)}%",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun calculateMA(
    kLines: List<KLine>,
    period: Int,
): List<Double?> =
    List(kLines.size) { index ->
        if (index < period - 1) return@List null
        var sum = 0.0
        for (i in (index - period + 1)..index) {
            sum += kLines[i].close
        }
        sum / period
    }

private fun generateKlineData(n: Int): List<KLine> {
    val data = mutableListOf<KLine>()
    var price = 18.48
    for (i in 0 until n) {
        val drift = (Random.nextDouble() - 0.48) * 0.6
        val vol = 0.2 + Random.nextDouble() * 0.4
        val openRaw = price + (Random.nextDouble() - 0.5) * 0.15
        val open = (openRaw * 100).roundToInt() / 100.0
        val closeRaw = open + drift
        val close = (closeRaw * 100).roundToInt() / 100.0
        val highRaw = maxOf(open, close) + Random.nextDouble() * vol
        val high = (highRaw * 100).roundToInt() / 100.0
        val lowRaw = minOf(open, close) - Random.nextDouble() * vol
        val low = (lowRaw * 100).roundToInt() / 100.0
        val volume = (100000 + Random.nextDouble() * 250000).toLong()
        val month = (5 + i / 30).coerceIn(1, 12)
        val day = (1 + i % 28).coerceIn(1, 28)
        val date = "2026-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
        val changeAmt = close - open
        val changePct = if (open != 0.0) (close - open) / open * 100.0 else 0.0
        data.add(
            KLine(
                date = date,
                open = open,
                close = close,
                high = high,
                low = low,
                volume = volume,
                turnover = volume * close,
                amplitude = 0.0,
                changePercent = changePct,
                changeAmount = changeAmt,
                turnoverRate = Random.nextDouble() * 0.8 + 0.1,
            ),
        )
        price = close
    }
    return data
}

@Preview(name = "Basic")
@Composable
private fun KLineChartBasicPreview() {
    val data = remember { generateKlineData(30) }
    GainfulTheme {
        Column(
            modifier = Modifier.padding(16.dp).background(MaterialTheme.colorScheme.surface).fillMaxWidth(),
        ) {
            KLineChart(
                kLines = data,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surface),
                plotHeight = 220.dp,
            )
        }
    }
}

@Preview(name = "With MA Lines")
@Composable
private fun KLineChartWithMAPreview() {
    val data = remember { generateKlineData(50) }
    GainfulTheme {
        Column(
            modifier = Modifier.padding(16.dp).background(MaterialTheme.colorScheme.surface).fillMaxWidth(),
        ) {
            KLineChart(
                kLines = data,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surface),
                plotHeight = 220.dp,
            )
        }
    }
}

@Preview(name = "Full")
@Composable
private fun KLineChartFullPreview() {
    val data = remember { generateKlineData(100) }
    GainfulTheme {
        Column(
            modifier = Modifier.padding(16.dp).background(MaterialTheme.colorScheme.surface).fillMaxWidth(),
        ) {
            KLineChart(
                kLines = data,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surface),
                plotHeight = 220.dp,
            )
        }
    }
}

@Preview(name = "Tooltip Content")
@Composable
private fun KLineTooltipPreview() {
    val sampleCandle =
        KLine(
            date = "2026-05-19",
            open = 18.48,
            close = 18.45,
            high = 18.85,
            low = 18.42,
            volume = 18317073,
            turnover = 337849997.85,
            amplitude = 0.0,
            changePercent = 0.05,
            changeAmount = 0.01,
            turnoverRate = 0.29,
        )
    GainfulTheme {
        Column(
            modifier = Modifier.padding(16.dp).background(MaterialTheme.colorScheme.surface),
        ) {
            KLineTooltip(candle = sampleCandle)
        }
    }
}
