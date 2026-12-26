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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.components.GainfulAdaptiveSheet
import com.yoke.gainful.model.StockPnlDetail
import com.yoke.gainful.ui.AutoSizeText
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
    GainfulAdaptiveSheet(
        onDismissRequest = onDismiss,
        header = {
            Column {
                Text(
                    text = stringResource(Res.string.pnl_detail_sheet_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (dateLabel != null) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Text(
                    text = stringResource(Res.string.pnl_detail_stock_count, details.size),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                .clip(MaterialTheme.shapes.medium)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(14.dp),
    ) {
        Text(
            text = stringResource(Res.string.pnl_detail_current_pnl),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        AutoSizeText(
            text = totalPnl.formatSigned(),
            maxFontSize = 26.sp,
            minFontSize = 18.sp,
            color = if (totalPnl >= 0) gainColor else lossColor,
            style =
                MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = FontFamily.Monospace,
                ),
            textAlign = TextAlign.Start,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SummaryStat(
                label = stringResource(Res.string.pnl_detail_fee),
                value = if (totalFee > 0) "-${totalFee.formatLocalized()}" else 0.0.formatLocalized(),
                color =
                    if (totalFee > 0) {
                        lossColor
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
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
                color =
                    if (totalDividend > 0) {
                        gainColor
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(Res.string.pnl_detail_dividend_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.stockName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail.assetId,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(Res.string.pnl_detail_total_pnl),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = detail.pnl.formatSigned(),
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace,
                    color = pnlColor,
                    modifier = Modifier.padding(top = 3.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricCell(
                label = stringResource(Res.string.pnl_detail_fee),
                value = if (detail.fee > 0) "-${detail.fee.formatLocalized()}" else 0.0.formatLocalized(),
                color =
                    if (detail.fee > 0) {
                        lossColor
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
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
                color =
                    if (detail.dividend > 0) {
                        gainColor
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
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
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
