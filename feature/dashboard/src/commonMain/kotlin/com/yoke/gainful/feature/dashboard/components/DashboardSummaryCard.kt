package com.yoke.gainful.feature.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.ui.AutoSizeText
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.feature.dashboard.generated.resources.Res
import gainful.feature.dashboard.generated.resources.historical_pnl
import gainful.feature.dashboard.generated.resources.today_pnl
import gainful.feature.dashboard.generated.resources.total_assets
import org.jetbrains.compose.resources.stringResource

private val SummaryLabelStyle =
    TextStyle(
        fontSize = 10.sp,
        lineHeight = 14.sp,
    )

private val SummaryValueStyle =
    TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
    )

private val SummaryPercentStyle =
    TextStyle(
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
    )

@Composable
internal fun DashboardSummaryCard(
    totalValue: Double,
    dayPnl: Double,
    dayPnlPercent: Double,
    historicalPnl: Double,
    historicalPnlPercent: Double,
    modifier: Modifier = Modifier,
) {
    DashboardCard(
        modifier = modifier,
        decoration =
            Modifier.drawWithCache {
                val brush =
                    Brush.linearGradient(
                        colorStops =
                            arrayOf(
                                0f to Gold.copy(alpha = 0.065f),
                                0.54f to Color.Transparent,
                                1f to Color.Transparent,
                            ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    )
                val radius = 84.dp.toPx()
                val center = Offset(size.width - 26.dp.toPx(), 14.dp.toPx())
                val outerStroke = Stroke(width = 44.dp.toPx())
                val middleStroke = Stroke(width = 20.dp.toPx())
                val ringStroke = Stroke(width = 1.dp.toPx())
                val outerColor = Gold.copy(alpha = 0.012f)
                val middleColor = Gold.copy(alpha = 0.022f)
                val ringColor = Gold.copy(alpha = 0.075f)
                onDrawBehind {
                    drawRect(brush)
                    drawCircle(
                        color = outerColor,
                        radius = radius + 22.dp.toPx(),
                        center = center,
                        style = outerStroke,
                    )
                    drawCircle(
                        color = middleColor,
                        radius = radius + 10.dp.toPx(),
                        center = center,
                        style = middleStroke,
                    )
                    drawCircle(
                        color = ringColor,
                        radius = radius,
                        center = center,
                        style = ringStroke,
                    )
                }
            },
    ) {
        DashboardCardHeader(title = stringResource(Res.string.total_assets))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth >= 680.dp) {
                ExpandedSummary(
                    totalValue = totalValue,
                    dayPnl = dayPnl,
                    dayPnlPercent = dayPnlPercent,
                    historicalPnl = historicalPnl,
                    historicalPnlPercent = historicalPnlPercent,
                )
            } else {
                CompactSummary(
                    totalValue = totalValue,
                    dayPnl = dayPnl,
                    dayPnlPercent = dayPnlPercent,
                    historicalPnl = historicalPnl,
                    historicalPnlPercent = historicalPnlPercent,
                )
            }
        }
    }
}

@Composable
private fun CompactSummary(
    totalValue: Double,
    dayPnl: Double,
    dayPnlPercent: Double,
    historicalPnl: Double,
    historicalPnlPercent: Double,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TotalValue(totalValue)
        Spacer(modifier = Modifier.height(12.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val dividerWidthPx = with(density) { 1.dp.roundToPx() }
            val columnSpacingPx = with(density) { 14.dp.roundToPx() }
            val columnWidthPx =
                ((constraints.maxWidth - dividerWidthPx - columnSpacingPx * 2) / 2).coerceAtLeast(0)
            val stacked =
                rememberSummaryStacked(
                    firstValue = dayPnl,
                    firstPercent = dayPnlPercent,
                    secondValue = historicalPnl,
                    secondPercent = historicalPnlPercent,
                    columnWidthPx = columnWidthPx,
                )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SummaryPnlColumn(
                    label = stringResource(Res.string.today_pnl),
                    value = dayPnl,
                    percent = dayPnlPercent,
                    stacked = stacked,
                    modifier = Modifier.weight(1f),
                )
                SummaryDivider(modifier = Modifier.height(if (stacked) 56.dp else 40.dp))
                SummaryPnlColumn(
                    label = stringResource(Res.string.historical_pnl),
                    value = historicalPnl,
                    percent = historicalPnlPercent,
                    stacked = stacked,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ExpandedSummary(
    totalValue: Double,
    dayPnl: Double,
    dayPnlPercent: Double,
    historicalPnl: Double,
    historicalPnlPercent: Double,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val dividerWidthPx = with(density) { 1.dp.roundToPx() }
        val columnPaddingPx = with(density) { 32.dp.roundToPx() }
        val weightedWidthPx = constraints.maxWidth - dividerWidthPx * 2
        val metricColumnWidthPx =
            ((weightedWidthPx * (1f / 3.2f)).toInt() - columnPaddingPx).coerceAtLeast(0)
        val stacked =
            rememberSummaryStacked(
                firstValue = dayPnl,
                firstPercent = dayPnlPercent,
                secondValue = historicalPnl,
                secondPercent = historicalPnlPercent,
                columnWidthPx = metricColumnWidthPx,
            )
        val dividerHeight = if (stacked) 56.dp else 48.dp

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1.2f).padding(end = 16.dp)) {
                TotalValue(totalValue)
            }
            SummaryDivider(modifier = Modifier.height(dividerHeight))
            SummaryPnlColumn(
                label = stringResource(Res.string.today_pnl),
                value = dayPnl,
                percent = dayPnlPercent,
                stacked = stacked,
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            )
            SummaryDivider(modifier = Modifier.height(dividerHeight))
            SummaryPnlColumn(
                label = stringResource(Res.string.historical_pnl),
                value = historicalPnl,
                percent = historicalPnlPercent,
                stacked = stacked,
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            )
        }
    }
}

@Composable
private fun TotalValue(totalValue: Double) {
    AutoSizeText(
        text = totalValue.formatLocalized(),
        maxFontSize = 30.sp,
        minFontSize = 22.sp,
        color = TextPrimary,
        fontWeight = FontWeight.ExtraBold,
        fontFamily = FontFamily.Monospace,
        textAlign = TextAlign.Start,
    )
}

@Composable
private fun SummaryPnlColumn(
    label: String,
    value: Double,
    percent: Double,
    stacked: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = if (value >= 0) gainColor else lossColor

    Column(modifier = modifier) {
        Text(
            text = label,
            style = SummaryLabelStyle,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        SummaryPnlValue(
            value = value,
            percent = percent,
            color = color,
            stacked = stacked,
        )
    }
}

/**
 * P&L value with its percentage beside it. When both no longer fit on one line (narrow card or
 * large font scale), the percentage moves under the value instead of truncating either number.
 */
@Composable
private fun SummaryPnlValue(
    value: Double,
    percent: Double,
    color: Color,
    stacked: Boolean,
) {
    val valueText = value.formatSigned()
    val percentText = "${percent.formatSigned()}%"

    if (stacked) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AutoSizeText(
                text = valueText,
                maxFontSize = 13.sp,
                minFontSize = 9.sp,
                color = color,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Start,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = percentText,
                style = SummaryPercentStyle,
                color = color.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = valueText,
                style = SummaryValueStyle,
                color = color,
                maxLines = 1,
            )
            Text(
                text = percentText,
                style = SummaryPercentStyle,
                color = color.copy(alpha = 0.85f),
                maxLines = 1,
                modifier = Modifier.padding(bottom = 1.dp),
            )
        }
    }
}

/**
 * Whether the value and percentage of either metric no longer share one line. The decision is
 * made once for both columns so the pair stays visually balanced when it switches to stacked.
 */
@Composable
private fun rememberSummaryStacked(
    firstValue: Double,
    firstPercent: Double,
    secondValue: Double,
    secondPercent: Double,
    columnWidthPx: Int,
): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val gapPx = with(density) { 5.dp.roundToPx() }
    return remember(
        firstValue,
        firstPercent,
        secondValue,
        secondPercent,
        columnWidthPx,
        gapPx,
        measurer,
    ) {
        measurer.metricOverflows(firstValue, firstPercent, columnWidthPx, gapPx) ||
            measurer.metricOverflows(secondValue, secondPercent, columnWidthPx, gapPx)
    }
}

private fun TextMeasurer.metricOverflows(
    value: Double,
    percent: Double,
    availableWidthPx: Int,
    gapPx: Int,
): Boolean {
    val valueWidth =
        measure(
            text = value.formatSigned(),
            style = SummaryValueStyle,
            maxLines = 1,
            softWrap = false,
        ).size.width
    val percentWidth =
        measure(
            text = "${percent.formatSigned()}%",
            style = SummaryPercentStyle,
            maxLines = 1,
            softWrap = false,
        ).size.width
    return valueWidth + gapPx + percentWidth > availableWidthPx
}

@Composable
private fun SummaryDivider(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .width(1.dp)
                .background(Border.copy(alpha = 0.6f)),
    )
}
