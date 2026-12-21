package com.yoke.gainful.feature.holdings.detail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatLocalizedDate
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.feature.holdings.detail.StockDetailUiState
import com.yoke.gainful.model.StockPositionStatus
import com.yoke.gainful.model.StockPositionSummary
import com.yoke.gainful.ui.AutoSizeText
import com.yoke.gainful.ui.LocalTimeZone
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.buy_average
import gainful.feature.holdings.generated.resources.closed_amount
import gainful.feature.holdings.generated.resources.closed_date
import gainful.feature.holdings.generated.resources.closed_positions
import gainful.feature.holdings.generated.resources.closed_quantity
import gainful.feature.holdings.generated.resources.cumulative_buys
import gainful.feature.holdings.generated.resources.cumulative_dividends
import gainful.feature.holdings.generated.resources.cumulative_gain
import gainful.feature.holdings.generated.resources.cumulative_sells
import gainful.feature.holdings.generated.resources.diluted_cost
import gainful.feature.holdings.generated.resources.distance_to_break_even
import gainful.feature.holdings.generated.resources.holding_days
import gainful.feature.holdings.generated.resources.holding_market_value
import gainful.feature.holdings.generated.resources.holding_pnl
import gainful.feature.holdings.generated.resources.holding_quantity
import gainful.feature.holdings.generated.resources.liquidation_price
import gainful.feature.holdings.generated.resources.my_position
import gainful.feature.holdings.generated.resources.safety_cushion
import gainful.feature.holdings.generated.resources.today_pnl
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

@Composable
internal fun PositionCard(state: StockDetailUiState.Success) {
    val position = state.position
    if (position.status == StockPositionStatus.NONE) return

    Column(
        modifier =
            Modifier
                .detailCard()
                .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(
                text = stringResource(Res.string.my_position),
                modifier = Modifier.weight(1f),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.holdingDays?.let { days ->
                    Text(
                        text = stringResource(Res.string.holding_days, days),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                PositionPill(position)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        PositionMain(state = state)
        Spacer(modifier = Modifier.height(16.dp))
        PositionGrid(state = state)
        Spacer(modifier = Modifier.height(12.dp))
        PositionFlows(position)
    }
}

@Composable
private fun PositionPill(position: StockPositionSummary) {
    val isHolding = position.status == StockPositionStatus.HOLDING
    val shape = MaterialTheme.shapes.extraSmall
    Text(
        text =
            if (isHolding) {
                stringResource(Res.string.holding_quantity, position.quantity.toInt())
            } else {
                stringResource(Res.string.closed_positions)
            },
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color =
            if (isHolding) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        maxLines = 1,
        modifier =
            Modifier
                .clip(shape)
                .background(
                    if (isHolding) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ).border(
                    width = 1.dp,
                    color =
                        if (isHolding) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    shape = shape,
                ).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun PositionMain(state: StockDetailUiState.Success) {
    val position = state.position
    val isHolding = position.status == StockPositionStatus.HOLDING
    val pnl = if (isHolding) state.totalGain else position.realizedGain
    val pnlPercent = if (isHolding) state.totalGainPercent else position.realizedGainPercent
    val pnlColor = if (pnl >= 0) gainColor else lossColor
    val canShowPnl = !isHolding || state.hasQuote
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val valueStyle = MaterialTheme.typography.headlineSmall

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text =
                    stringResource(
                        if (isHolding) Res.string.holding_market_value else Res.string.closed_amount,
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = muted,
            )
            Spacer(modifier = Modifier.height(4.dp))
            AutoSizeText(
                text =
                    if (isHolding) {
                        if (state.hasQuote) state.marketValue.formatLocalized() else "--"
                    } else {
                        position.totalSells.formatLocalized()
                    },
                maxFontSize = valueStyle.fontSize,
                minFontSize = MaterialTheme.typography.titleLarge.fontSize,
                style = valueStyle.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Start,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text =
                    stringResource(
                        if (isHolding) Res.string.holding_pnl else Res.string.cumulative_gain,
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = muted,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (canShowPnl) pnl.formatSigned() else "--",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace,
                color = if (canShowPnl) pnlColor else muted,
                maxLines = 1,
            )
            Text(
                text = if (canShowPnl) "${pnlPercent.formatSigned()}%" else "--",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = if (canShowPnl) pnlColor else muted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PositionGrid(state: StockDetailUiState.Success) {
    val timeZone = LocalTimeZone.current
    val position = state.position
    val isHolding = position.status == StockPositionStatus.HOLDING
    val todayPnl = state.todayPnl
    val todayColor =
        when {
            todayPnl == null -> MaterialTheme.colorScheme.onSurfaceVariant
            todayPnl >= 0 -> gainColor
            else -> lossColor
        }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isHolding) {
            PositionGridCell(
                label = stringResource(Res.string.diluted_cost),
                value = position.averageCost.formatLocalized(),
                valueColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            PositionGridCell(
                label = stringResource(Res.string.today_pnl),
                value = todayPnl?.formatSigned() ?: "--",
                valueColor = todayColor,
                modifier = Modifier.weight(1f),
            )
            PositionGridCell(
                label =
                    stringResource(
                        if (state.isAboveBreakEven) Res.string.safety_cushion else Res.string.distance_to_break_even,
                    ),
                value =
                    state.breakEvenPercent?.let { "${abs(it).formatSigned()}%" } ?: "--",
                modifier = Modifier.weight(1f),
            )
        } else {
            PositionGridCell(
                label = stringResource(Res.string.buy_average),
                value = position.buyAveragePrice.formatLocalized(),
                valueColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            PositionGridCell(
                label = stringResource(Res.string.liquidation_price),
                value = position.lastSellPrice.formatLocalized(),
                modifier = Modifier.weight(1f),
            )
            PositionGridCell(
                label = stringResource(Res.string.closed_date),
                value = position.lastSellDate.formatLocalizedDate(timeZone),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PositionGridCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun PositionFlows(position: StockPositionSummary) {
    val isHolding = position.status == StockPositionStatus.HOLDING
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowCell(
                label = stringResource(Res.string.cumulative_buys),
                value = position.totalBuys.formatLocalized(),
                modifier = Modifier.weight(1f),
            )
            FlowCell(
                label =
                    stringResource(
                        if (isHolding) Res.string.cumulative_sells else Res.string.closed_quantity,
                    ),
                value =
                    if (isHolding) {
                        position.totalSells.formatLocalized()
                    } else {
                        stringResource(Res.string.holding_quantity, position.soldQuantity.toInt())
                    },
                modifier = Modifier.weight(1f),
            )
            FlowCell(
                label = stringResource(Res.string.cumulative_dividends),
                value = position.totalDividends.formatLocalized(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FlowCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
