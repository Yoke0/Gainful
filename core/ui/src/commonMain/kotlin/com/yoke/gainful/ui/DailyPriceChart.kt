package com.yoke.gainful.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatCompact
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDark
import com.yoke.gainful.designsystem.theme.GoldLight
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.Surface2
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.kline_amount
import gainful.core.ui.generated.resources.kline_amplitude
import gainful.core.ui.generated.resources.kline_badge_buy
import gainful.core.ui.generated.resources.kline_badge_dividend
import gainful.core.ui.generated.resources.kline_badge_sell
import gainful.core.ui.generated.resources.kline_daily_chart_description
import gainful.core.ui.generated.resources.kline_dividend_line
import gainful.core.ui.generated.resources.kline_total_quantity
import gainful.core.ui.generated.resources.kline_trade_count
import gainful.core.ui.generated.resources.kline_trade_line
import gainful.core.ui.generated.resources.kline_turnover
import gainful.core.ui.generated.resources.kline_turnover_rate
import gainful.core.ui.generated.resources.kline_volume
import gainful.core.ui.generated.resources.trade_fee_label
import gainful.core.ui.generated.resources.trade_price_label
import gainful.core.ui.generated.resources.trade_shares_format
import gainful.core.ui.generated.resources.trade_type_buy
import gainful.core.ui.generated.resources.trade_type_sell
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.time.Instant

private val DayPointMinWidth = 0.6.dp
private val DayPointMaxWidth = 10.dp
private val DayPointDefaultWidth = 3.2.dp
private val DayPadLeft = 6.dp
private val DayPadRight = 42.dp
private val DayPadTop = 16.dp
private val DayPadBottom = 22.dp
private val MarkerRadius = 7.5.dp
private val MarkerHitRadius = 18.dp

internal data class TradeMarker(
    val date: String,
    val type: TransactionType,
    val transactions: List<Transaction>,
    val index: Int,
    val price: Double,
)

private data class DayPlot(
    val pan: Int,
    val visibleCount: Int,
    val yMin: Double,
    val yMax: Double,
    val padLeft: Float,
    val padTop: Float,
    val plotW: Float,
    val plotH: Float,
) {
    fun x(index: Int): Float {
        if (visibleCount <= 1) return padLeft + plotW / 2f
        return padLeft + (index - pan) / (visibleCount - 1).toFloat() * plotW
    }

    fun y(value: Double): Float {
        val range = (yMax - yMin).takeIf { it > 0.0 } ?: 1.0
        return padTop + (1.0 - (value - yMin) / range).toFloat() * plotH
    }
}

/**
 * Groups buy/sell transactions by trading day and type, snapping each group to the latest
 * K-line date that is not after the trade date.
 */
internal fun buildTradeMarkers(
    kLines: List<KLine>,
    transactions: List<Transaction>,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): List<TradeMarker> {
    if (kLines.isEmpty()) return emptyList()

    val groups = linkedMapOf<Pair<String, TransactionType>, MutableList<Transaction>>()
    transactions.forEach { transaction ->
        if (transaction.type != TransactionType.BUY && transaction.type != TransactionType.SELL) return@forEach
        val date = tradeDateString(transaction.tradeDate, timeZone)
        groups.getOrPut(date to transaction.type) { mutableListOf() }.add(transaction)
    }

    return groups
        .mapNotNull { (key, trades) ->
            val (date, type) = key
            var index = -1
            var lower = 0
            var upper = kLines.lastIndex
            while (lower <= upper) {
                val middle = lower + (upper - lower) / 2
                if (kLines[middle].date <= date) {
                    index = middle
                    lower = middle + 1
                } else {
                    upper = middle - 1
                }
            }
            if (index < 0) return@mapNotNull null

            val totalQuantity = trades.sumOf { it.quantity }
            val price =
                if (totalQuantity > 0.0) {
                    trades.sumOf { it.price * it.quantity } / totalQuantity
                } else {
                    trades.first().price
                }
            TradeMarker(
                date = date,
                type = type,
                transactions = trades.sortedBy { it.tradeDate },
                index = index,
                price = price,
            )
        }.sortedWith(compareBy({ it.index }, { if (it.type == TransactionType.BUY) 0 else 1 }))
}

internal fun formatDayAxisLabel(
    date: String,
    spanDays: Long,
): String {
    val parts = date.take(10).split("-")
    if (parts.size < 3) return date
    return when {
        spanDays <= 180 -> "${parts[1]}-${parts[2]}"
        spanDays <= 1100 -> "${parts[0].takeLast(2)}/${parts[1]}"
        else -> "${parts[0]}/${parts[1]}"
    }
}

internal fun dailyRangeStats(visible: List<KLine>): ChartRangeStats? {
    if (visible.isEmpty()) return null
    val firstClose = visible.first().close
    val lastClose = visible.last().close
    return ChartRangeStats(
        changePercent = if (firstClose > 0.0) (lastClose - firstClose) / firstClose * 100 else 0.0,
        high = visible.maxOf { it.high },
        low = visible.minOf { it.low },
    )
}

/** Keeps sub-point drag movement until it adds up to a full chart point. */
internal fun dailyPanPosition(
    currentPan: Float,
    deltaX: Float,
    pointStep: Float,
    maxPan: Int,
): Float = (currentPan - deltaX / pointStep.coerceAtLeast(0.0001f)).coerceIn(0f, maxPan.toFloat())

internal fun dailyVisibleIndex(index: Int?, pan: Int, visibleCount: Int): Int? =
    index?.takeIf { it in pan until pan + visibleCount }

/** Resolves overlapping hit areas by distance, with the topmost marker winning ties. */
internal fun nearestTradeMarker(
    markers: List<TradeMarker>,
    position: Offset,
    hitRadius: Float,
    markerPosition: (TradeMarker) -> Offset,
): TradeMarker? {
    var nearest: TradeMarker? = null
    var nearestDistanceSquared = hitRadius * hitRadius
    markers.forEach { marker ->
        val delta = markerPosition(marker) - position
        val distanceSquared = delta.x * delta.x + delta.y * delta.y
        if (distanceSquared <= nearestDistanceSquared) {
            nearest = marker
            nearestDistanceSquared = distanceSquared
        }
    }
    return nearest
}

@Composable
fun DailyPriceChart(
    kLines: List<KLine>,
    transactions: List<Transaction>,
    modifier: Modifier = Modifier,
    onVisibleStatsChanged: (ChartRangeStats) -> Unit = {},
    onTradeClick: (String) -> Unit = {},
) {
    if (kLines.isEmpty()) return

    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val textMeasurer = rememberTextMeasurer()
    val timeZone = remember { TimeZone.currentSystemDefault() }
    val dailyChartDescription = stringResource(Res.string.kline_daily_chart_description)
    val buyLabel = stringResource(Res.string.kline_badge_buy)
    val sellLabel = stringResource(Res.string.kline_badge_sell)

    val minPointWidth = with(density) { DayPointMinWidth.toPx() }
    val maxPointWidth = with(density) { DayPointMaxWidth.toPx() }
    val defaultPointWidth = with(density) { DayPointDefaultWidth.toPx() }
    val padLeft = with(density) { DayPadLeft.toPx() }
    val padRight = with(density) { DayPadRight.toPx() }
    val padTop = with(density) { DayPadTop.toPx() }
    val padBottom = with(density) { DayPadBottom.toPx() }
    val markerRadius = with(density) { MarkerRadius.toPx() }
    val markerHitRadius = with(density) { MarkerHitRadius.toPx() }

    var pointWidth by remember(kLines, defaultPointWidth) { mutableFloatStateOf(defaultPointWidth) }
    var panIndex by remember(kLines) { mutableIntStateOf(-1) }
    var selectedIndex by remember(kLines) { mutableStateOf<Int?>(null) }
    var hoverIndex by remember(kLines) { mutableStateOf<Int?>(null) }
    var hoverMarker by remember(kLines, transactions) { mutableStateOf<TradeMarker?>(null) }
    var tooltipSize by remember { mutableStateOf(IntSize.Zero) }

    val markers = remember(kLines, transactions, timeZone) { buildTradeMarkers(kLines, transactions, timeZone) }
    val tradesByDate =
        remember(transactions, timeZone) {
            transactions.groupBy { tradeDateString(it.tradeDate, timeZone) }
        }
    val gain = gainColor
    val loss = lossColor
    val currentOnStats by rememberUpdatedState(onVisibleStatsChanged)
    val currentOnTradeClick by rememberUpdatedState(onTradeClick)

    BoxWithConstraints(
        modifier =
            modifier
                .semantics { contentDescription = dailyChartDescription }
                .onSizeChanged { tooltipSize = IntSize.Zero },
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx =
            if (constraints.hasBoundedHeight) {
                constraints.maxHeight.toFloat()
            } else {
                with(density) { 280.dp.toPx() }
            }
        val plotW = (widthPx - padLeft - padRight).coerceAtLeast(1f)
        val plotH = (heightPx - padTop - padBottom).coerceAtLeast(1f)
        val visibleCount = floor(plotW / pointWidth).toInt().coerceIn(1, kLines.size)
        val maxPan = (kLines.size - visibleCount).coerceAtLeast(0)
        val pan = if (panIndex < 0) maxPan else panIndex.coerceIn(0, maxPan)
        val visible = kLines.subList(pan, pan + visibleCount)
        val visibleMarkers =
            remember(markers, pan, visibleCount) {
                markers.filter { it.index in pan until pan + visibleCount }
            }
        val (yMin, yMax) = yRange(visible, visibleMarkers)
        val plot = DayPlot(pan, visibleCount, yMin, yMax, padLeft, padTop, plotW, plotH)
        val stats = remember(pan, visibleCount, kLines) { dailyRangeStats(visible) }
        val span = spanDays(visible.first().date, visible.last().date)
        val plotWState = rememberUpdatedState(plotW)
        val plotState = rememberUpdatedState(plot)
        val markersState = rememberUpdatedState(visibleMarkers)

        LaunchedEffect(stats) { stats?.let(currentOnStats) }

        fun nearestIndex(x: Float): Int {
            val current = plotState.value
            val ratio = ((x - current.padLeft) / current.plotW).coerceIn(0f, 1f)
            val local = (ratio * (current.visibleCount - 1)).roundToInt()
            return (current.pan + local).coerceIn(0, kLines.size - 1)
        }

        fun findMarker(position: Offset): TradeMarker? {
            val current = plotState.value
            return nearestTradeMarker(markersState.value, position, markerHitRadius) { marker ->
                Offset(current.x(marker.index), current.y(marker.price))
            }
        }

        fun zoomAt(
            anchorX: Float,
            factor: Float,
        ) {
            val currentWidth = pointWidth
            val targetWidth = (currentWidth * factor).coerceIn(minPointWidth, maxPointWidth)
            if (abs(targetWidth - currentWidth) < 0.01f) return

            val currentPlotW = plotWState.value
            val currentVisible = floor(currentPlotW / currentWidth).toInt().coerceIn(1, kLines.size)
            val currentMaxPan = (kLines.size - currentVisible).coerceAtLeast(0)
            val currentPan = if (panIndex < 0) currentMaxPan else panIndex.coerceIn(0, currentMaxPan)
            val ratio = ((anchorX - padLeft) / currentPlotW).coerceIn(0f, 1f)
            val anchorIndex = currentPan + ratio * (currentVisible - 1).coerceAtLeast(1)

            val newVisible = floor(currentPlotW / targetWidth).toInt().coerceIn(1, kLines.size)
            val newPan = (anchorIndex - ratio * (newVisible - 1).coerceAtLeast(1)).roundToInt()
            pointWidth = targetWidth
            panIndex = newPan.coerceIn(0, (kLines.size - newVisible).coerceAtLeast(0))
            selectedIndex = null
            hoverIndex = null
            hoverMarker = null
        }

        fun handleTap(position: Offset) {
            val marker = findMarker(position)
            if (marker != null) {
                currentOnTradeClick(marker.transactions.first().id)
                return
            }
            selectedIndex = nearestIndex(position.x)
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(kLines, transactions, density) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var lastX = down.position.x
                            var lastY = down.position.y
                            var totalDx = 0f
                            var totalDy = 0f
                            var mode = 0
                            var pinchStartDistance = 0f
                            var pinchStartWidth = 0f
                            var moved = false
                            var fractionalPan: Float? = null

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (pressed.size >= 2) {
                                    val first = pressed[0].position
                                    val second = pressed[1].position
                                    val distance = (first - second).getDistance()
                                    val center = Offset((first.x + second.x) / 2f, (first.y + second.y) / 2f)
                                    if (mode != 3) {
                                        mode = 3
                                        pinchStartDistance = distance
                                        pinchStartWidth = pointWidth
                                    } else if (distance > 0f && pinchStartDistance > 0f) {
                                        val target =
                                            (pinchStartWidth * distance / pinchStartDistance)
                                                .coerceIn(minPointWidth, maxPointWidth)
                                        if (abs(target - pointWidth) > 0.01f) {
                                            zoomAt(center.x, target / pointWidth)
                                        }
                                    }
                                    pressed.forEach { it.consume() }
                                    moved = true
                                    continue
                                }

                                if (mode == 3) continue

                                val change = pressed.first()
                                val dx = change.position.x - lastX
                                val dy = change.position.y - lastY
                                lastX = change.position.x
                                lastY = change.position.y
                                totalDx += dx
                                totalDy += dy

                                if (mode == 0 && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                                    mode = if (abs(totalDx) > abs(totalDy)) 1 else 2
                                }
                                when (mode) {
                                    1 -> {
                                        val currentPlotW = plotWState.value
                                        val currentVisible =
                                            floor(currentPlotW / pointWidth).toInt().coerceIn(1, kLines.size)
                                        val currentMaxPan = (kLines.size - currentVisible).coerceAtLeast(0)
                                        val currentPan =
                                            if (panIndex < 0) {
                                                currentMaxPan
                                            } else {
                                                panIndex.coerceIn(0, currentMaxPan)
                                            }
                                        val step = currentPlotW / (currentVisible - 1).coerceAtLeast(1)
                                        val nextPan =
                                            dailyPanPosition(
                                                currentPan = fractionalPan ?: currentPan.toFloat(),
                                                deltaX = if (fractionalPan == null) totalDx else dx,
                                                pointStep = step,
                                                maxPan = currentMaxPan,
                                            )
                                        fractionalPan = nextPan
                                        panIndex = nextPan.roundToInt()
                                        selectedIndex = null
                                        hoverIndex = null
                                        hoverMarker = null
                                        change.consume()
                                        moved = true
                                    }

                                    2 -> {
                                        break
                                    }
                                }
                            }

                            if (!moved && mode == 0) {
                                handleTap(down.position)
                            }
                        }
                    }
                    .pointerInput(kLines, transactions, density) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Move -> {
                                        if (event.changes.isEmpty()) continue
                                        val change = event.changes.first()
                                        if (change.pressed) continue
                                        val marker = findMarker(change.position)
                                        hoverMarker = marker
                                        hoverIndex = if (marker == null) nearestIndex(change.position.x) else null
                                    }

                                    PointerEventType.Exit -> {
                                        hoverMarker = null
                                        hoverIndex = null
                                    }

                                    else -> {}
                                }
                            }
                        }
                    }
                    .pointerInput(kLines, transactions, density) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type != PointerEventType.Scroll) continue
                                val modifiers = event.keyboardModifiers
                                if (!modifiers.isCtrlPressed && !modifiers.isMetaPressed) continue
                                if (event.changes.isEmpty()) continue
                                val change = event.changes.first()
                                val delta = change.scrollDelta.y
                                if (delta == 0f) continue
                                zoomAt(change.position.x, if (delta < 0f) 1.12f else 0.89f)
                                change.consume()
                            }
                        }
                    },
        ) {
            val activeMarker = hoverMarker?.takeIf { it in visibleMarkers }
            val activeIndex =
                if (activeMarker == null) {
                    dailyVisibleIndex(hoverIndex ?: selectedIndex, pan, visibleCount)
                } else {
                    null
                }

            Canvas(modifier = Modifier.fillMaxSize()) {
                drawDayChart(
                    plot = plot,
                    visible = visible,
                    markers = visibleMarkers,
                    span = span,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    padRight = padRight,
                    padBottom = padBottom,
                    textMeasurer = textMeasurer,
                    axisStyle = TextStyle(fontSize = 9.sp, color = TextMuted),
                    markerTextStyle = TextStyle(fontSize = 7.2.sp, fontWeight = FontWeight.Bold),
                    buyLabel = buyLabel,
                    sellLabel = sellLabel,
                    gain = gain,
                    loss = loss,
                    activeIndex = activeIndex,
                    activeMarker = activeMarker,
                    markerRadius = markerRadius,
                    atLatest = plot.pan + plot.visibleCount >= kLines.size,
                )
            }

            val marker = activeMarker
            if (marker != null) {
                val anchorX = plot.x(marker.index)
                val anchorY = plot.y(marker.price)
                MarkerTooltip(
                    marker = marker,
                    offset =
                        tooltipOffset(
                            anchorX = anchorX,
                            anchorY = anchorY,
                            tooltipSize = tooltipSize,
                            viewportWidth = widthPx,
                            viewportHeight = heightPx,
                            gap = with(density) { 12.dp.toPx() },
                        ),
                    onSizeChanged = { tooltipSize = it },
                )
            } else if (activeIndex != null) {
                val candle = kLines[activeIndex]
                val anchorX = plot.x(activeIndex)
                val anchorY = plot.y(candle.close)
                CandleTooltip(
                    candle = candle,
                    trades = tradesByDate[candle.date].orEmpty(),
                    offset =
                        tooltipOffset(
                            anchorX = anchorX,
                            anchorY = anchorY,
                            tooltipSize = tooltipSize,
                            viewportWidth = widthPx,
                            viewportHeight = heightPx,
                            gap = with(density) { 12.dp.toPx() },
                        ),
                    onSizeChanged = { tooltipSize = it },
                )
            }
        }
    }
}

private fun yRange(
    visible: List<KLine>,
    markers: List<TradeMarker>,
): Pair<Double, Double> {
    var rawMin = Double.MAX_VALUE
    var rawMax = -Double.MAX_VALUE
    visible.forEach { candle ->
        rawMin = minOf(rawMin, candle.low, candle.close)
        rawMax = maxOf(rawMax, candle.high, candle.close)
    }
    markers.forEach { marker ->
        rawMin = minOf(rawMin, marker.price)
        rawMax = maxOf(rawMax, marker.price)
    }
    val span = (rawMax - rawMin).coerceAtLeast(0.0001)
    val padding = if (markers.isEmpty()) 0.04 else 0.08
    return (rawMin - span * padding) to (rawMax + span * padding)
}

private fun spanDays(
    first: String,
    last: String,
): Long =
    runCatching {
        LocalDate.parse(last.take(10)).toEpochDays() - LocalDate.parse(first.take(10)).toEpochDays()
    }.getOrDefault(0L).coerceAtLeast(1L)

private fun tradeDateString(
    tradeDate: Long,
    timeZone: TimeZone,
): String = Instant.fromEpochMilliseconds(tradeDate).toLocalDateTime(timeZone).date.toString()

private fun DrawScope.drawDayChart(
    plot: DayPlot,
    visible: List<KLine>,
    markers: List<TradeMarker>,
    span: Long,
    widthPx: Float,
    heightPx: Float,
    padRight: Float,
    padBottom: Float,
    textMeasurer: TextMeasurer,
    axisStyle: TextStyle,
    markerTextStyle: TextStyle,
    buyLabel: String,
    sellLabel: String,
    gain: Color,
    loss: Color,
    activeIndex: Int?,
    activeMarker: TradeMarker?,
    markerRadius: Float,
    atLatest: Boolean,
) {
    val range = (plot.yMax - plot.yMin).coerceAtLeast(0.0001)
    val axisDecimals =
        when {
            range >= 100.0 -> 0
            range >= 10.0 -> 1
            else -> 2
        }

    for (i in 0..3) {
        val t = i / 3f
        val gy = plot.padTop + plot.plotH * t
        drawLine(
            color = Color.White.copy(alpha = 0.045f),
            start = Offset(plot.padLeft, gy),
            end = Offset(plot.padLeft + plot.plotW, gy),
            strokeWidth = 1f,
        )
        val value = plot.yMax - range * t
        val measured = textMeasurer.measure(value.formatLocalized(axisDecimals), axisStyle)
        drawText(
            measured,
            topLeft = Offset(widthPx - 2f - measured.size.width, gy - measured.size.height / 2f),
        )
    }

    val tickCount = minOf(7, plot.visibleCount)
    if (tickCount > 1) {
        var lastRight = -Float.MAX_VALUE
        for (i in 0 until tickCount) {
            val local = (i.toFloat() * (plot.visibleCount - 1) / (tickCount - 1)).roundToInt()
            val measured = textMeasurer.measure(formatDayAxisLabel(visible[local].date, span), axisStyle)
            val cx = plot.x(plot.pan + local)
            val left =
                when (i) {
                    0 -> cx
                    tickCount - 1 -> cx - measured.size.width
                    else -> cx - measured.size.width / 2f
                }
            if (left > 0f && left + measured.size.width < widthPx - padRight + 2f && left - lastRight >= 4f) {
                drawText(measured, topLeft = Offset(left, heightPx - padBottom + 4f))
                lastRight = left + measured.size.width
            }
        }
    }

    val linePath = Path()
    visible.forEachIndexed { index, candle ->
        val x = plot.x(plot.pan + index)
        val y = plot.y(candle.close)
        if (index == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
    }

    val bottom = heightPx - padBottom
    val areaPath =
        Path().apply {
            addPath(linePath)
            lineTo(plot.x(plot.pan + plot.visibleCount - 1), bottom)
            lineTo(plot.x(plot.pan), bottom)
            close()
        }
    drawPath(
        path = areaPath,
        brush =
            Brush.verticalGradient(
                colors = listOf(Gold.copy(alpha = 0.26f), Gold.copy(alpha = 0f)),
                startY = plot.padTop,
                endY = bottom,
            ),
    )
    drawPath(
        path = linePath,
        brush = Brush.horizontalGradient(listOf(GoldDark, GoldLight, Gold)),
        style =
            Stroke(
                width = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
    )

    if (atLatest) {
        val lastX = plot.x(plot.pan + plot.visibleCount - 1)
        val lastY = plot.y(visible.last().close)
        drawCircle(Gold.copy(alpha = 0.26f), radius = 5.5.dp.toPx(), center = Offset(lastX, lastY), style = Stroke(1.dp.toPx()))
        drawCircle(GoldLight, radius = 3.1.dp.toPx(), center = Offset(lastX, lastY))
        drawCircle(Surface, radius = 3.1.dp.toPx(), center = Offset(lastX, lastY), style = Stroke(2.dp.toPx()))
    }

    markers.forEach { marker ->
        val x = plot.x(marker.index)
        val y = plot.y(marker.price)
        val closeY = plot.y(visible[(marker.index - plot.pan).coerceIn(0, visible.lastIndex)].close)
        val color = if (marker.type == TransactionType.BUY) gain else loss
        drawLine(
            color = color.copy(alpha = 0.42f),
            start = Offset(x, y),
            end = Offset(x, closeY),
            strokeWidth = 1.dp.toPx(),
        )
        if (activeMarker == marker) {
            drawCircle(Gold.copy(alpha = 0.055f), radius = 14.dp.toPx(), center = Offset(x, y))
        }
        drawCircle(Surface, radius = markerRadius, center = Offset(x, y))
        drawCircle(color, radius = markerRadius, center = Offset(x, y), style = Stroke(1.4.dp.toPx()))
        val label =
            (if (marker.type == TransactionType.BUY) buyLabel else sellLabel) +
                if (marker.transactions.size > 1) marker.transactions.size.toString() else ""
        val measured = textMeasurer.measure(label, markerTextStyle.copy(color = color))
        drawText(
            measured,
            topLeft = Offset(x - measured.size.width / 2f, y - measured.size.height / 2f),
        )
    }

    if (activeIndex != null) {
        val candle = visible.getOrNull(activeIndex - plot.pan)
        if (candle != null) {
            val x = plot.x(activeIndex)
            val y = plot.y(candle.close)
            drawLine(
                color = Gold.copy(alpha = 0.48f),
                start = Offset(x, plot.padTop),
                end = Offset(x, plot.padTop + plot.plotH),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f)),
            )
            drawCircle(GoldLight, radius = 3.4.dp.toPx(), center = Offset(x, y))
            drawCircle(Surface, radius = 3.4.dp.toPx(), center = Offset(x, y), style = Stroke(2.dp.toPx()))
        }
    }
}

private fun tooltipOffset(
    anchorX: Float,
    anchorY: Float,
    tooltipSize: IntSize,
    viewportWidth: Float,
    viewportHeight: Float,
    gap: Float,
): IntOffset {
    val width = tooltipSize.width.toFloat()
    val height = tooltipSize.height.toFloat()
    val x =
        if (anchorX + gap + width < viewportWidth) {
            anchorX + gap
        } else {
            (anchorX - gap - width).coerceAtLeast(4f)
        }
    val y =
        if (anchorY - gap - height > 4f) {
            anchorY - gap - height
        } else {
            (anchorY + gap).coerceAtMost((viewportHeight - height - 4f).coerceAtLeast(4f))
        }
    return IntOffset(x.roundToInt(), y.roundToInt())
}

@Composable
private fun CandleTooltip(
    candle: KLine,
    trades: List<Transaction>,
    offset: IntOffset,
    onSizeChanged: (IntSize) -> Unit,
) {
    val changeColor = if (candle.changePercent >= 0) gainColor else lossColor
    TooltipShell(offset = offset, width = 220.dp, onSizeChanged = onSizeChanged) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = candle.date,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
            )
            Text(
                text = "${candle.changePercent.formatSigned()}%",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = changeColor,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = candle.close.formatLocalized(),
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            color = TextPrimary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TooltipCell(
                label = stringResource(Res.string.kline_volume),
                value = candle.volume.toDouble().formatCompact(),
                modifier = Modifier.weight(1f),
            )
            TooltipCell(
                label = stringResource(Res.string.kline_turnover),
                value = candle.turnover.formatCompact(),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TooltipCell(
                label = stringResource(Res.string.kline_turnover_rate),
                value = "${candle.turnoverRate.formatLocalized()}%",
                modifier = Modifier.weight(1f),
            )
            TooltipCell(
                label = stringResource(Res.string.kline_amplitude),
                value = "${candle.amplitude.formatLocalized()}%",
                modifier = Modifier.weight(1f),
            )
        }
        if (trades.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
            Spacer(modifier = Modifier.height(6.dp))
            trades.sortedBy { it.tradeDate }.forEach { trade ->
                TradeTooltipRow(trade = trade)
            }
        }
    }
}

@Composable
private fun TradeTooltipRow(trade: Transaction) {
    val isDividend = trade.type == TransactionType.DIVIDEND
    val badgeColor =
        when (trade.type) {
            TransactionType.BUY -> gainColor
            TransactionType.SELL -> lossColor
            TransactionType.DIVIDEND -> GoldLight
        }
    val badge =
        when (trade.type) {
            TransactionType.BUY -> stringResource(Res.string.kline_badge_buy)
            TransactionType.SELL -> stringResource(Res.string.kline_badge_sell)
            TransactionType.DIVIDEND -> stringResource(Res.string.kline_badge_dividend)
        }
    val text =
        if (isDividend) {
            stringResource(Res.string.kline_dividend_line, trade.amount.formatLocalized())
        } else {
            val typeLabel =
                stringResource(
                    if (trade.type == TransactionType.BUY) Res.string.trade_type_buy else Res.string.trade_type_sell,
                )
            stringResource(
                Res.string.kline_trade_line,
                typeLabel,
                stringResource(Res.string.trade_shares_format, trade.quantity.toInt()),
                trade.price.formatLocalized(),
            )
        }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = badge,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = badgeColor,
            modifier =
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeColor.copy(alpha = 0.12f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
        )
        Text(
            text = text,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            color = TextSecondary,
        )
    }
}

@Composable
private fun MarkerTooltip(
    marker: TradeMarker,
    offset: IntOffset,
    onSizeChanged: (IntSize) -> Unit,
) {
    val isBuy = marker.type == TransactionType.BUY
    val color = if (isBuy) gainColor else lossColor
    val typeLabel = stringResource(if (isBuy) Res.string.trade_type_buy else Res.string.trade_type_sell)
    val badge = stringResource(if (isBuy) Res.string.kline_badge_buy else Res.string.kline_badge_sell)
    val totalQuantity = marker.transactions.sumOf { it.quantity }
    val totalAmount = marker.transactions.sumOf { it.amount }

    TooltipShell(offset = offset, width = 190.dp, onSizeChanged = onSizeChanged) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = badge,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(color.copy(alpha = 0.12f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
            )
            Text(
                text =
                    if (marker.transactions.size > 1) {
                        "$typeLabel ${stringResource(Res.string.kline_trade_count, marker.transactions.size)}"
                    } else {
                        "$typeLabel ${stringResource(Res.string.trade_shares_format, totalQuantity.toInt())}"
                    },
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (marker.transactions.size == 1) {
            val trade = marker.transactions.first()
            TooltipCell(
                label = stringResource(Res.string.trade_price_label),
                value = trade.price.formatLocalized(),
            )
            Spacer(modifier = Modifier.height(3.dp))
            TooltipCell(
                label = stringResource(Res.string.kline_amount),
                value = trade.amount.formatLocalized(),
            )
            Spacer(modifier = Modifier.height(3.dp))
            TooltipCell(
                label = stringResource(Res.string.trade_fee_label),
                value = trade.fee.formatLocalized(),
            )
        } else {
            TooltipCell(
                label = stringResource(Res.string.kline_total_quantity),
                value = stringResource(Res.string.trade_shares_format, totalQuantity.toInt()),
            )
            Spacer(modifier = Modifier.height(3.dp))
            TooltipCell(
                label = stringResource(Res.string.kline_amount),
                value = totalAmount.formatLocalized(),
            )
        }
    }
}

@Composable
private fun TooltipShell(
    offset: IntOffset,
    width: Dp,
    onSizeChanged: (IntSize) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .offset { offset }
                .onSizeChanged(onSizeChanged)
                .width(width)
                .clip(RoundedCornerShape(12.dp))
                .background(Surface2)
                .border(1.dp, Gold.copy(alpha = 0.24f), RoundedCornerShape(12.dp))
                .padding(10.dp),
        content = content,
    )
}

@Composable
private fun TooltipCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = label, fontSize = 8.sp, color = TextMuted, maxLines = 1)
        Text(
            text = value,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = TextSecondary,
            maxLines = 1,
        )
    }
}
