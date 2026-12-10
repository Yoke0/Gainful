package com.yoke.gainful.feature.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.ui.PnlSparkline
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.feature.dashboard.generated.resources.Res
import gainful.feature.dashboard.generated.resources.holdings_count_unit
import gainful.feature.dashboard.generated.resources.holdings_overview
import gainful.feature.dashboard.generated.resources.view_all_holdings
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

private val DashboardHoldingRowHeight = 64.dp

@Composable
internal fun DashboardHoldingsSection(
    holdings: List<HoldingDisplay>,
    dailyPnl: Map<String, List<Double>>,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (holdings.isEmpty()) return

    val sorted = remember(holdings) { holdings.sortedByDescending { it.totalMarketValue } }
    val visible = sorted.take(5)

    DashboardCard(modifier = modifier) {
        DashboardCardHeader(
            title = stringResource(Res.string.holdings_overview),
            trailing = { CountPill(count = holdings.size) },
        )

        visible.forEachIndexed { index, holding ->
            HoldingRow(
                holding = holding,
                dailyPnl = dailyPnl[holding.assetId].orEmpty(),
                showDivider = index != visible.lastIndex,
            )
        }

        if (sorted.size > visible.size) {
            ViewAllRow(onClick = onViewAll)
        }
    }
}

@Composable
private fun HoldingRow(
    holding: HoldingDisplay,
    dailyPnl: List<Double>,
    showDivider: Boolean,
) {
    val pnlColor = if (holding.totalGain >= 0) gainColor else lossColor

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(DashboardHoldingRowHeight)
                .drawBehind {
                    if (showDivider) {
                        val stroke = 1.dp.toPx()
                        drawLine(
                            color = Border.copy(alpha = 0.68f),
                            start = Offset(0f, size.height - stroke / 2f),
                            end = Offset(size.width, size.height - stroke / 2f),
                            strokeWidth = stroke,
                        )
                    }
                },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = holding.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = holding.code,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = TextMuted,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(
            modifier = Modifier.width(100.dp),
            horizontalAlignment = Alignment.End,
        ) {
            BasicText(
                text = if (holding.hasQuote) holding.totalMarketValue.formatLocalized() else "--",
                modifier = Modifier.fillMaxWidth(),
                style =
                    TextStyle(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (holding.hasQuote) TextPrimary else TextMuted,
                        textAlign = TextAlign.End,
                    ),
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 15.sp),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(4.dp))
            BasicText(
                text = if (holding.hasQuote) holding.totalGain.formatSigned() else "--",
                modifier = Modifier.fillMaxWidth(),
                style =
                    TextStyle(
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        color = if (holding.hasQuote) pnlColor else TextMuted,
                        textAlign = TextAlign.End,
                    ),
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 10.sp),
                maxLines = 1,
            )
        }

        Box(
            modifier =
                Modifier
                    .width(50.dp)
                    .height(34.dp),
        ) {
            if (dailyPnl.size >= 2) {
                PnlSparkline(
                    values = dailyPnl,
                    modifier = Modifier.fillMaxSize(),
                    positiveColor = pnlColor,
                    negativeColor = pnlColor,
                )
            }
        }
    }
}

@Composable
private fun ViewAllRow(onClick: () -> Unit) {
    Column {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Border.copy(alpha = 0.5f)),
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clickable(onClick = onClick),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.view_all_holdings),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Gold,
            )
            Icon(
                painter = painterResource(DsRes.drawable.ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = Gold.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun CountPill(count: Int) {
    DashboardHeaderPill {
        Text(
            text = count.toString(),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = Gold,
        )
        Text(
            text = stringResource(Res.string.holdings_count_unit),
            fontSize = 10.sp,
            color = TextSecondary,
        )
    }
}
