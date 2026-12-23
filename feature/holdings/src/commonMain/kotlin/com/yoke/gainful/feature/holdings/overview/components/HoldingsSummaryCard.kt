package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.holding_pnl
import gainful.feature.holdings.generated.resources.today_pnl
import gainful.feature.holdings.generated.resources.total_assets
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun HoldingsSummaryCard(
    totalValue: Double,
    totalDayPnl: Double,
    totalDayPnlPct: Double,
    holdingPnl: Double,
    holdingPnlPct: Double,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.large
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .drawWithCache {
                    val brush =
                        Brush.linearGradient(
                            colorStops =
                                arrayOf(
                                    0f to primary.copy(alpha = 0.065f),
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
                    val outerColor = primary.copy(alpha = 0.012f)
                    val middleColor = primary.copy(alpha = 0.022f)
                    val ringColor = primary.copy(alpha = 0.075f)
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
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 11.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.total_assets),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(5.dp))

            Text(
                text = totalValue.formatLocalized(),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PnlColumn(
                    label = stringResource(Res.string.today_pnl),
                    value = totalDayPnl,
                    percent = totalDayPnlPct,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier =
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outlineVariant),
                )
                PnlColumn(
                    label = stringResource(Res.string.holding_pnl),
                    value = holdingPnl,
                    percent = holdingPnlPct,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PnlColumn(
    label: String,
    value: Double,
    percent: Double,
    modifier: Modifier = Modifier,
) {
    val color = if (value >= 0) gainColor else lossColor

    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = value.formatSigned(),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = color,
                maxLines = 1,
            )
            Text(
                text = "${percent.formatSigned()}%",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = color.copy(alpha = 0.82f),
                maxLines = 1,
            )
        }
    }
}
