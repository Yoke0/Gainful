package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatLocalizedDate
import com.yoke.gainful.common.extensions.formatLocalizedMonthDay
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.common.extensions.localYear
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.model.currentPricePnl
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.gainDimColor
import com.yoke.gainful.ui.lossColor
import com.yoke.gainful.ui.lossDimColor
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.buy_badge
import gainful.feature.holdings.generated.resources.dividend_badge
import gainful.feature.holdings.generated.resources.quantity_unit
import gainful.feature.holdings.generated.resources.sell_badge
import gainful.feature.holdings.generated.resources.trade_bar_content_description
import gainful.feature.holdings.generated.resources.trade_bar_dividend_content_description
import gainful.feature.holdings.generated.resources.trade_count_unit
import gainful.feature.holdings.generated.resources.trade_hint_end
import gainful.feature.holdings.generated.resources.trade_hint_scroll
import gainful.feature.holdings.generated.resources.trade_legend_dividend
import gainful.feature.holdings.generated.resources.trade_legend_gain
import gainful.feature.holdings.generated.resources.trade_legend_loss
import gainful.feature.holdings.generated.resources.trade_no_data
import gainful.feature.holdings.generated.resources.trade_no_quote
import gainful.feature.holdings.generated.resources.trade_pnl_compact_value
import gainful.feature.holdings.generated.resources.trade_pnl_subtitle
import gainful.feature.holdings.generated.resources.trade_pnl_title
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val TradePlotHeight = 112.dp
private val TradeBarWidth = 22.dp
private val TradeColumnWidth = 47.dp
private val TradeColumnGap = 6.dp
private val TradePlotPadding = 14.dp
private val TradeYearRowHeight = 12.dp
private val TradeYearRowGap = 3.dp
private val TradeChartBodyHeight = 170.dp
private val TradeTrackHeight = TradeChartBodyHeight + TradeYearRowHeight + TradeYearRowGap
private val TradeFadeWidth = 14.dp

internal data class TradePnlBar(
    val id: String,
    val tradeDate: Long,
    val year: Int,
    val isYearStart: Boolean,
    val type: TransactionType,
    val pnl: Double,
    val quantity: Double,
    val price: Double,
    val amount: Double,
)

internal data class TradeBarGeometry(
    val top: Dp,
    val height: Dp,
    val labelTop: Dp,
)

internal data class TradeChartGeometry(
    val zeroY: Dp,
    val bars: List<TradeBarGeometry>,
)

internal fun buildTradePnlBars(
    trades: List<Transaction>,
    currentPrice: Double,
    timeZone: TimeZone,
): List<TradePnlBar> {
    val sorted =
        trades.sortedWith(
            compareByDescending<Transaction> { it.tradeDate }.thenByDescending { it.timestamp },
        )
    var previousYear: Int? = null
    return sorted.map { trade ->
        val year = trade.tradeDate.localYear(timeZone)
        val isYearStart = year != previousYear
        previousYear = year
        TradePnlBar(
            id = trade.id,
            tradeDate = trade.tradeDate,
            year = year,
            isYearStart = isYearStart,
            type = trade.type,
            pnl = trade.currentPricePnl(currentPrice),
            quantity = trade.quantity,
            price = trade.price,
            amount = trade.amount,
        )
    }
}

internal fun computeTradeChartGeometry(
    pnls: List<Double>,
    plotHeight: Dp = TradePlotHeight,
    padding: Dp = TradePlotPadding,
): TradeChartGeometry {
    val usable = plotHeight - padding * 2f
    val maxPos = maxOf(0.0, pnls.maxOrNull() ?: 0.0)
    val maxNeg = maxOf(0.0, -(pnls.minOrNull() ?: 0.0))
    val totalRange = maxPos + maxNeg
    val zeroY = if (totalRange > 0.0) padding + usable * (maxPos / totalRange).toFloat() else plotHeight / 2f

    val bars =
        pnls.map { pnl ->
            val height =
                if (totalRange > 0.0) {
                    maxOf(2.dp, usable * (abs(pnl) / totalRange).toFloat())
                } else {
                    2.dp
                }
            val top = if (pnl >= 0.0) zeroY - height else zeroY
            val labelTop = if (pnl >= 0.0) top - 12.dp else top + height + 2.dp
            TradeBarGeometry(top = top, height = height, labelTop = labelTop)
        }
    return TradeChartGeometry(zeroY = zeroY, bars = bars)
}

internal fun formatChartPnl(value: Double): String {
    if (value == 0.0) return "0"
    return if (abs(value) >= 10_000.0) formatTenThousands(value) else formatWhole(value)
}

private fun formatTenThousands(value: Double): String {
    val sign = if (value >= 0.0) "+" else "-"
    val absolute = abs(value) / 10_000.0
    var whole = absolute.toLong()
    var fraction = ((absolute - whole) * 100.0).roundToInt()
    if (fraction == 100) {
        whole += 1
        fraction = 0
    }
    return "$sign$whole.${fraction.toString().padStart(2, '0')}"
}

private fun formatWhole(value: Double): String {
    val rounded = value.roundToLong()
    val sign = if (rounded >= 0L) "+" else "-"
    val digits = abs(rounded).toString()
    val grouped = digits.reversed().chunked(3).joinToString(",").reversed()
    return "$sign$grouped"
}

@Composable
internal fun TradePnlChart(
    trades: List<Transaction>,
    currentPrice: Double,
    timeZone: TimeZone,
    modifier: Modifier = Modifier,
) {
    if (trades.isEmpty()) {
        TradeChartEmpty(message = stringResource(Res.string.trade_no_data), modifier = modifier)
        return
    }
    if (currentPrice <= 0.0) {
        TradeChartEmpty(message = stringResource(Res.string.trade_no_quote), modifier = modifier)
        return
    }

    val bars = remember(trades, currentPrice, timeZone) { buildTradePnlBars(trades, currentPrice, timeZone) }
    val geometry = remember(bars) { computeTradeChartGeometry(bars.map { it.pnl }) }
    val hasDividend = bars.any { it.type == TransactionType.DIVIDEND }

    Column(modifier = modifier.chartCard()) {
        TradeChartHeader(count = bars.size)
        Spacer(modifier = Modifier.height(8.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val visibleCount =
                ((maxWidth + TradeColumnGap) / (TradeColumnWidth + TradeColumnGap))
                    .toInt()
                    .coerceAtLeast(1)
            val scrollable = bars.size > visibleCount
            val trackWidth =
                TradeColumnWidth * bars.size.toFloat() +
                    TradeColumnGap * (bars.size - 1).coerceAtLeast(0).toFloat()
            val scrollState = rememberScrollState()
            val fadePx = with(LocalDensity.current) { TradeFadeWidth.toPx() }
            val isFading by remember(scrollState, scrollable) {
                derivedStateOf { scrollable && scrollState.value < scrollState.maxValue }
            }
            val atEnd by remember(scrollState) {
                derivedStateOf { scrollState.maxValue == 0 || scrollState.value >= scrollState.maxValue }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                if (scrollable) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isFading) {
                                        Modifier.graphicsLayer {
                                            compositingStrategy = CompositingStrategy.Offscreen
                                        }.drawWithContent {
                                            drawContent()
                                            if (size.width > 0f) {
                                                val start = (1f - fadePx / size.width).coerceIn(0f, 1f)
                                                drawRect(
                                                    brush =
                                                        Brush.horizontalGradient(
                                                            0f to Color.White,
                                                            start to Color.White,
                                                            1f to Color.Transparent,
                                                        ),
                                                    blendMode = BlendMode.DstIn,
                                                )
                                            }
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                    ) {
                        Box(modifier = Modifier.horizontalScroll(scrollState)) {
                            TradeChartTrack(
                                bars = bars,
                                geometry = geometry,
                                width = trackWidth,
                                timeZone = timeZone,
                            )
                        }
                    }
                } else {
                    TradeChartTrack(
                        bars = bars,
                        geometry = geometry,
                        width = trackWidth,
                        timeZone = timeZone,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                TradeChartFooter(
                    hasDividend = hasDividend,
                    scrollable = scrollable,
                    atEnd = atEnd,
                )
            }
        }
    }
}

@Composable
private fun TradeChartHeader(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column {
            Text(
                text = stringResource(Res.string.trade_pnl_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(Res.string.trade_pnl_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(Res.string.trade_count_unit),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TradeChartTrack(
    bars: List<TradePnlBar>,
    geometry: TradeChartGeometry,
    width: Dp,
    timeZone: TimeZone,
) {
    Box(
        modifier =
            Modifier
                .width(width)
                .height(TradeTrackHeight),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .offset(y = TradeYearRowHeight + TradeYearRowGap + geometry.zeroY)
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(TradeTrackHeight),
            horizontalArrangement = Arrangement.spacedBy(TradeColumnGap),
            verticalAlignment = Alignment.Top,
        ) {
            bars.forEachIndexed { index, bar ->
                TradeBarColumn(
                    bar = bar,
                    geometry = geometry.bars[index],
                    showYearSeparator = bar.isYearStart && index > 0,
                    timeZone = timeZone,
                )
            }
        }
    }
}

@Composable
private fun TradeBarColumn(
    bar: TradePnlBar,
    geometry: TradeBarGeometry,
    showYearSeparator: Boolean,
    timeZone: TimeZone,
) {
    val isDividend = bar.type == TransactionType.DIVIDEND
    val colors = MaterialTheme.colorScheme
    val primary = colors.primary
    val neutral = colors.onSurfaceVariant
    val barColor =
        when {
            isDividend -> Gold
            bar.pnl > 0.0 -> gainColor
            bar.pnl < 0.0 -> lossColor
            else -> neutral
        }
    val gain = gainColor
    val loss = lossColor
    val barBrush =
        remember(isDividend, bar.pnl, gain, loss, neutral) {
            when {
                isDividend -> {
                    Brush.verticalGradient(listOf(Gold.copy(alpha = 0.98f), Gold.copy(alpha = 0.48f)))
                }

                bar.pnl > 0.0 -> {
                    Brush.verticalGradient(listOf(gain.copy(alpha = 0.98f), gain.copy(alpha = 0.5f)))
                }

                bar.pnl < 0.0 -> {
                    Brush.verticalGradient(listOf(loss.copy(alpha = 0.5f), loss.copy(alpha = 0.98f)))
                }

                else -> {
                    SolidColor(neutral.copy(alpha = 0.55f))
                }
            }
        }
    val typeLabel =
        when (bar.type) {
            TransactionType.BUY -> stringResource(Res.string.buy_badge)
            TransactionType.SELL -> stringResource(Res.string.sell_badge)
            TransactionType.DIVIDEND -> stringResource(Res.string.dividend_badge)
        }
    val typeColor =
        when (bar.type) {
            TransactionType.BUY -> gainColor
            TransactionType.SELL -> lossColor
            TransactionType.DIVIDEND -> primary
        }
    val typeBackground =
        when (bar.type) {
            TransactionType.BUY -> gainDimColor
            TransactionType.SELL -> lossDimColor
            TransactionType.DIVIDEND -> colors.primaryContainer
        }
    val dateLabel = bar.tradeDate.formatLocalizedMonthDay(timeZone)
    val fullDateLabel = bar.tradeDate.formatLocalizedDate(timeZone)
    val formattedPnl = formatChartPnl(bar.pnl)
    val valueLabel =
        if (abs(bar.pnl) >= 10_000.0) {
            stringResource(Res.string.trade_pnl_compact_value, formattedPnl)
        } else {
            formattedPnl
        }
    val description =
        if (isDividend) {
            stringResource(
                Res.string.trade_bar_dividend_content_description,
                fullDateLabel,
                typeLabel,
                bar.amount.formatLocalized(),
            )
        } else {
            stringResource(
                Res.string.trade_bar_content_description,
                fullDateLabel,
                typeLabel,
                bar.quantity.toInt(),
                stringResource(Res.string.quantity_unit),
                bar.price.formatLocalized(),
                bar.pnl.formatSigned(),
            )
        }

    Column(
        modifier =
            Modifier
                .width(TradeColumnWidth)
                .then(
                    if (showYearSeparator) {
                        Modifier.drawBehind {
                            val x = -TradeColumnGap.toPx() / 2f
                            drawLine(
                                brush =
                                    Brush.verticalGradient(
                                        colors = listOf(Gold.copy(alpha = 0.55f), Gold.copy(alpha = 0.05f)),
                                        startY = 0f,
                                        endY = size.height,
                                    ),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TradeYearLabel(bar = bar)
        Spacer(modifier = Modifier.height(TradeYearRowGap))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(TradePlotHeight),
        ) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = geometry.top)
                        .width(TradeBarWidth)
                        .height(geometry.height)
                        .clip(RoundedCornerShape(3.dp))
                        .background(barBrush),
            )
            Text(
                text = valueLabel,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = geometry.labelTop)
                        .width(TradeColumnWidth),
                fontSize = 8.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = barColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }

        Text(
            text = dateLabel,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            color = neutral,
            maxLines = 1,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = typeLabel,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = typeColor,
            maxLines = 1,
            modifier =
                Modifier
                    .padding(top = 4.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(typeBackground)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun TradeYearLabel(bar: TradePnlBar) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(TradeYearRowHeight),
        contentAlignment = Alignment.Center,
    ) {
        if (bar.isYearStart) {
            Text(
                text = bar.year.toString(),
                fontSize = 9.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.5.sp,
                color = Gold.copy(alpha = 0.9f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TradeChartFooter(
    hasDividend: Boolean,
    scrollable: Boolean,
    atEnd: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = colors.outlineVariant,
                        start = Offset.Zero,
                        end = Offset(size.width, 0f),
                        strokeWidth = 1.dp.toPx(),
                    )
                }.padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChartLegendItem(color = gainColor, label = stringResource(Res.string.trade_legend_gain))
            ChartLegendItem(color = lossColor, label = stringResource(Res.string.trade_legend_loss))
            if (hasDividend) {
                ChartLegendItem(color = Gold, label = stringResource(Res.string.trade_legend_dividend))
            }
        }
        if (scrollable) {
            Text(
                text =
                    stringResource(
                        if (atEnd) Res.string.trade_hint_end else Res.string.trade_hint_scroll,
                    ),
                fontSize = 8.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .width(5.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(color),
        )
        Text(
            text = label,
            fontSize = 8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun TradeChartEmpty(
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.chartCard()) {
        Text(
            text = stringResource(Res.string.trade_pnl_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(Res.string.trade_pnl_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(80.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Modifier.chartCard(): Modifier =
    this
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.large)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.54f))
        .padding(12.dp)
