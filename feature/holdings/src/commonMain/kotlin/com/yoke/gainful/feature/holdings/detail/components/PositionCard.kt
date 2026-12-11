package com.yoke.gainful.feature.holdings.detail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatLocalizedDate
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.theme.Background
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.GoldLight
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.feature.holdings.detail.StockDetailUiState
import com.yoke.gainful.model.StockPositionStatus
import com.yoke.gainful.model.StockPositionSummary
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
import gainful.feature.holdings.generated.resources.current_price
import gainful.feature.holdings.generated.resources.diluted_cost
import gainful.feature.holdings.generated.resources.holding_market_value
import gainful.feature.holdings.generated.resources.holding_pnl
import gainful.feature.holdings.generated.resources.holding_quantity
import gainful.feature.holdings.generated.resources.liquidation_price
import gainful.feature.holdings.generated.resources.my_position
import gainful.feature.holdings.generated.resources.today_pnl
import org.jetbrains.compose.resources.stringResource

private val FlowShape = RoundedCornerShape(10.dp)

@Composable
internal fun PositionCard(state: StockDetailUiState.Success) {
    val position = state.position
    if (position.status == StockPositionStatus.NONE) return

    BoxWithConstraints(
        modifier =
            Modifier
                .detailCard()
                .padding(16.dp),
    ) {
        val compact = maxWidth < 300.dp
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle(stringResource(Res.string.my_position))
                PositionPill(position)
            }
            Spacer(modifier = Modifier.height(15.dp))
            PositionMain(state = state, compact = compact)
            Spacer(modifier = Modifier.height(15.dp))
            PositionGrid(state = state)
            Spacer(modifier = Modifier.height(11.dp))
            PositionFlows(position)
        }
    }
}

@Composable
private fun PositionPill(position: StockPositionSummary) {
    val isHolding = position.status == StockPositionStatus.HOLDING
    Text(
        text =
            if (isHolding) {
                stringResource(Res.string.holding_quantity, position.quantity.toInt())
            } else {
                stringResource(Res.string.closed_positions)
            },
        fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
        color = if (isHolding) GoldLight else TextSecondary,
        maxLines = 1,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (isHolding) {
                        GoldLight.copy(alpha = 0.12f)
                    } else {
                        Background.copy(alpha = 0.60f)
                    },
                ).border(
                    width = 1.dp,
                    color = if (isHolding) GoldLight.copy(alpha = 0.24f) else Border,
                    shape = RoundedCornerShape(50),
                ).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun PositionMain(
    state: StockDetailUiState.Success,
    compact: Boolean,
) {
    val position = state.position
    val isHolding = position.status == StockPositionStatus.HOLDING
    val pnl = if (isHolding) state.totalGain else position.realizedGain
    val pnlPercent = if (isHolding) state.totalGainPercent else position.realizedGainPercent
    val pnlColor = if (pnl >= 0) gainColor else lossColor
    val canShowPnl = !isHolding || state.hasQuote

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
                fontSize = 9.sp,
                color = TextMuted,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text =
                    if (isHolding) {
                        if (state.hasQuote) state.marketValue.formatLocalized() else "--"
                    } else {
                        position.totalSells.formatLocalized()
                    },
                fontSize = if (compact) 21.sp else 25.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = TextPrimary,
                maxLines = 1,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text =
                    stringResource(
                        if (isHolding) Res.string.holding_pnl else Res.string.cumulative_gain,
                    ),
                fontSize = 9.sp,
                color = TextMuted,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = if (canShowPnl) pnl.formatSigned() else "--",
                fontSize = if (compact) 14.sp else 17.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = if (canShowPnl) pnlColor else TextMuted,
                maxLines = 1,
            )
            Text(
                text = if (canShowPnl) "${pnlPercent.formatSigned()}%" else "--",
                fontSize = if (compact) 9.5.sp else 10.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (canShowPnl) pnlColor else TextMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PositionGrid(state: StockDetailUiState.Success) {
    val position = state.position
    val isHolding = position.status == StockPositionStatus.HOLDING
    val todayPnl = state.todayPnl
    val todayColor =
        when {
            todayPnl == null -> TextSecondary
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
                valueColor = GoldLight,
                modifier = Modifier.weight(1f),
            )
            PositionGridCell(
                label = stringResource(Res.string.today_pnl),
                value = todayPnl?.formatSigned() ?: "--",
                valueColor = todayColor,
                modifier = Modifier.weight(1f),
            )
            PositionGridCell(
                label = stringResource(Res.string.current_price),
                value = if (state.hasQuote) state.price.formatLocalized() else "--",
                modifier = Modifier.weight(1f),
            )
        } else {
            PositionGridCell(
                label = stringResource(Res.string.buy_average),
                value = position.buyAveragePrice.formatLocalized(),
                valueColor = GoldLight,
                modifier = Modifier.weight(1f),
            )
            PositionGridCell(
                label = stringResource(Res.string.liquidation_price),
                value = position.lastSellPrice.formatLocalized(),
                modifier = Modifier.weight(1f),
            )
            PositionGridCell(
                label = stringResource(Res.string.closed_date),
                value = position.lastSellDate.formatLocalizedDate(),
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
    valueColor: Color = TextSecondary,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 9.sp,
            color = TextMuted,
            maxLines = 1,
        )
        Text(
            text = value,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun PositionFlows(position: StockPositionSummary) {
    val isHolding = position.status == StockPositionStatus.HOLDING
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(FlowShape)
                .background(Background.copy(alpha = 0.46f))
                .border(1.dp, Border.copy(alpha = 0.72f), FlowShape)
                .padding(horizontal = 10.dp, vertical = 9.dp),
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

@Composable
private fun FlowCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 8.sp,
            color = TextMuted,
            maxLines = 1,
        )
        Text(
            text = value,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = TextSecondary,
            maxLines = 1,
        )
    }
}
