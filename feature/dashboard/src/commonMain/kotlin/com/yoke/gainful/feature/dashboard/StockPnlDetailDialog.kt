package com.yoke.gainful.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.components.GainfulBottomSheet
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDim
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.model.StockPnlDetail
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.feature.dashboard.generated.resources.Res
import gainful.feature.dashboard.generated.resources.pnl_detail_current_pnl
import gainful.feature.dashboard.generated.resources.pnl_detail_dividend
import gainful.feature.dashboard.generated.resources.pnl_detail_dividend_note
import gainful.feature.dashboard.generated.resources.pnl_detail_fee
import gainful.feature.dashboard.generated.resources.pnl_detail_gain
import gainful.feature.dashboard.generated.resources.pnl_detail_no_records
import gainful.feature.dashboard.generated.resources.pnl_detail_non_trading_day
import gainful.feature.dashboard.generated.resources.pnl_detail_sheet_title
import gainful.feature.dashboard.generated.resources.pnl_detail_stock_count
import gainful.feature.dashboard.generated.resources.pnl_detail_total_pnl
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun StockPnlDetailDialog(
    details: List<StockPnlDetail>,
    isNonTradingDay: Boolean = false,
    dateLabel: String? = null,
    onDismiss: () -> Unit,
) {
    ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = TextUnit.Unspecified)) {
        GainfulBottomSheet(
            onDismissRequest = onDismiss,
            header = {
                Column {
                    Text(
                        text = stringResource(Res.string.pnl_detail_sheet_title),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Gold,
                        letterSpacing = 1.6.sp,
                    )
                    if (dateLabel != null) {
                        Text(
                            text = dateLabel,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            modifier = Modifier.padding(top = 7.dp),
                        )
                    }
                    Text(
                        text = stringResource(Res.string.pnl_detail_stock_count, details.size),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TextMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (details.isEmpty()) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text =
                                if (isNonTradingDay) {
                                    stringResource(Res.string.pnl_detail_non_trading_day)
                                } else {
                                    stringResource(Res.string.pnl_detail_no_records)
                                },
                            fontSize = 11.sp,
                            color = TextMuted,
                        )
                    }
                } else {
                    PnlDetailSummary(details)
                    details.forEach { detail ->
                        StockPnlDetailItem(detail)
                    }
                }
            }
        }
    }
}

@Composable
private fun PnlDetailSummary(details: List<StockPnlDetail>) {
    val totalFee = details.sumOf { it.fee }
    val totalGain = details.sumOf { it.dailyPnl }
    val totalDividend = details.sumOf { it.dividend }
    val totalPnl = details.sumOf { it.pnl }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                .background(GoldDim)
                .padding(13.dp),
    ) {
        Text(
            text = stringResource(Res.string.pnl_detail_current_pnl),
            fontSize = 9.sp,
            color = TextMuted,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = totalPnl.formatSigned(),
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            color = if (totalPnl >= 0) gainColor else lossColor,
        )
        Spacer(modifier = Modifier.height(9.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SummaryStat(
                label = stringResource(Res.string.pnl_detail_fee),
                value = if (totalFee > 0) "-${totalFee.formatLocalized()}" else 0.0.formatLocalized(),
                color = if (totalFee > 0) lossColor else TextMuted,
                modifier = Modifier.weight(1f),
            )
            SummaryStat(
                label = stringResource(Res.string.pnl_detail_gain),
                value = totalGain.formatSigned(),
                color = if (totalGain >= 0) gainColor else lossColor,
                modifier = Modifier.weight(1f),
            )
            SummaryStat(
                label = stringResource(Res.string.pnl_detail_dividend),
                value = if (totalDividend > 0) "+${totalDividend.formatLocalized()}" else "--",
                color = if (totalDividend > 0) gainColor else TextMuted,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(Res.string.pnl_detail_dividend_note),
            fontSize = 9.sp,
            color = TextSecondary,
        )
    }
}

@Composable
private fun SummaryStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 9.sp,
            color = TextMuted,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = color,
        )
    }
}

@Composable
private fun StockPnlDetailItem(detail: StockPnlDetail) {
    val pnlColor = if (detail.pnl >= 0) gainColor else lossColor

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Card)
                .border(1.dp, Border, RoundedCornerShape(14.dp))
                .padding(13.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.stockName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail.assetId,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted,
                    letterSpacing = 0.2.sp,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(Res.string.pnl_detail_total_pnl),
                    fontSize = 8.sp,
                    color = TextMuted,
                )
                Text(
                    text = detail.pnl.formatSigned(),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = pnlColor,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MetricCell(
                label = stringResource(Res.string.pnl_detail_fee),
                value = if (detail.fee > 0) "-${detail.fee.formatLocalized()}" else 0.0.formatLocalized(),
                color = if (detail.fee > 0) lossColor else TextMuted,
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                label = stringResource(Res.string.pnl_detail_gain),
                value = detail.dailyPnl.formatSigned(),
                color = if (detail.dailyPnl >= 0) gainColor else lossColor,
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                label = stringResource(Res.string.pnl_detail_dividend),
                value = if (detail.dividend > 0) "+${detail.dividend.formatLocalized()}" else "--",
                color = if (detail.dividend > 0) gainColor else TextMuted,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Surface)
                .padding(horizontal = 9.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            color = TextMuted,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = color,
            maxLines = 1,
        )
    }
}
