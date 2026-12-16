package com.yoke.gainful.feature.dashboard.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Border.copy(alpha = 0.55f)),
        )
        Spacer(modifier = Modifier.height(9.dp))
        SummaryMetricRow(
            label = stringResource(Res.string.today_pnl),
            value = dayPnl,
            percent = dayPnlPercent,
        )
        Spacer(modifier = Modifier.height(8.dp))
        SummaryMetricRow(
            label = stringResource(Res.string.historical_pnl),
            value = historicalPnl,
            percent = historicalPnlPercent,
        )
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1.2f)) {
            TotalValue(totalValue)
        }
        SummaryDivider()
        ExpandedMetric(
            label = stringResource(Res.string.today_pnl),
            value = dayPnl,
            percent = dayPnlPercent,
            modifier = Modifier.weight(1f),
        )
        SummaryDivider()
        ExpandedMetric(
            label = stringResource(Res.string.historical_pnl),
            value = historicalPnl,
            percent = historicalPnlPercent,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TotalValue(totalValue: Double) {
    AutoSizeText(
        text = totalValue.formatLocalized(),
        modifier = Modifier.fillMaxWidth(),
        maxFontSize = 30.sp,
        minFontSize = 22.sp,
        color = TextPrimary,
        fontWeight = FontWeight.ExtraBold,
        fontFamily = FontFamily.Monospace,
        textAlign = TextAlign.Start,
    )
}

@Composable
private fun SummaryMetricRow(
    label: String,
    value: Double,
    percent: Double,
) {
    val color = if (value >= 0) gainColor else lossColor

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1.2f),
            fontSize = 9.5.sp,
            color = TextMuted,
            maxLines = 1,
        )
        Text(
            text = value.formatSigned(),
            modifier = Modifier.weight(1f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = color,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
        Text(
            text = "${percent.formatSigned()}%",
            modifier = Modifier.width(58.dp),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = color.copy(alpha = 0.85f),
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
private fun ExpandedMetric(
    label: String,
    value: Double,
    percent: Double,
    modifier: Modifier = Modifier,
) {
    val color = if (value >= 0) gainColor else lossColor

    Column(modifier = modifier.padding(horizontal = 14.dp)) {
        Text(
            text = label,
            fontSize = 9.5.sp,
            color = TextMuted,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value.formatSigned(),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = color,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "${percent.formatSigned()}%",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = color.copy(alpha = 0.85f),
            maxLines = 1,
        )
    }
}

@Composable
private fun SummaryDivider() {
    Box(
        modifier =
            Modifier
                .width(1.dp)
                .height(48.dp)
                .background(Border.copy(alpha = 0.6f)),
    )
}
