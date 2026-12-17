package com.yoke.gainful.feature.holdings.detail.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatLocalizedDate
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.components.GainfulFilterChip
import com.yoke.gainful.feature.holdings.detail.StockDetailIntent
import com.yoke.gainful.feature.holdings.detail.StockDetailUiState
import com.yoke.gainful.feature.holdings.detail.TradeFilter
import com.yoke.gainful.model.StockPositionStatus
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.model.currentPricePnl
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.gainDimColor
import com.yoke.gainful.ui.lossColor
import com.yoke.gainful.ui.lossDimColor
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.amount
import gainful.feature.holdings.generated.resources.avoided_loss_per_share
import gainful.feature.holdings.generated.resources.buy
import gainful.feature.holdings.generated.resources.buy_badge
import gainful.feature.holdings.generated.resources.buy_quantity
import gainful.feature.holdings.generated.resources.cash_dividend
import gainful.feature.holdings.generated.resources.current_price_pnl
import gainful.feature.holdings.generated.resources.dividend
import gainful.feature.holdings.generated.resources.dividend_badge
import gainful.feature.holdings.generated.resources.dividend_income
import gainful.feature.holdings.generated.resources.fee
import gainful.feature.holdings.generated.resources.filter_all
import gainful.feature.holdings.generated.resources.filter_empty
import gainful.feature.holdings.generated.resources.price_difference_per_share
import gainful.feature.holdings.generated.resources.price_vs_trade
import gainful.feature.holdings.generated.resources.sell
import gainful.feature.holdings.generated.resources.sell_badge
import gainful.feature.holdings.generated.resources.sell_quantity
import gainful.feature.holdings.generated.resources.trade_count
import gainful.feature.holdings.generated.resources.trade_meta
import gainful.feature.holdings.generated.resources.trade_records
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TradesCard(
    state: StockDetailUiState.Success,
    onIntent: (StockDetailIntent) -> Unit,
) {
    if (state.position.status == StockPositionStatus.NONE) return

    val highlightRequester = remember { BringIntoViewRequester() }
    val flash = remember { Animatable(0f) }
    LaunchedEffect(state.highlightNonce, state.highlightedTradeId) {
        if (state.highlightedTradeId == null) return@LaunchedEffect
        delay(60)
        highlightRequester.bringIntoView()
        flash.snapTo(1f)
        flash.animateTo(0f, animationSpec = tween(durationMillis = 1400))
        onIntent(StockDetailIntent.ConsumeTradeHighlight)
    }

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
            SectionTitle(stringResource(Res.string.trade_records))
            CountPill(count = state.transactions.size)
        }

        Spacer(modifier = Modifier.height(12.dp))
        TradeFilters(state = state, onIntent = onIntent)
        Spacer(modifier = Modifier.height(12.dp))

        val filtered = state.filteredTransactions
        if (filtered.isEmpty()) {
            Text(
                text = stringResource(Res.string.filter_empty),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.forEach { trade ->
                    val isHighlighted = trade.id == state.highlightedTradeId
                    val rowModifier =
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (isHighlighted) {
                                    Modifier.bringIntoViewRequester(highlightRequester)
                                } else {
                                    Modifier
                                },
                            )
                    TradeRow(
                        trade = trade,
                        timeZone = state.time.timeZone,
                        currentPrice = state.price,
                        hasQuote = state.hasQuote,
                        expanded = trade.id == state.expandedTradeId,
                        isHighlighted = isHighlighted,
                        flashProgress = { flash.value },
                        modifier = rowModifier,
                        onClick = { onIntent(StockDetailIntent.ToggleTradeExpanded(trade.id)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CountPill(count: Int) {
    val shape = MaterialTheme.shapes.extraSmall
    Text(
        text = stringResource(Res.string.trade_count, count),
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        modifier =
            Modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.20f), shape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun TradeFilters(
    state: StockDetailUiState.Success,
    onIntent: (StockDetailIntent) -> Unit,
) {
    val filters = listOf(TradeFilter.ALL, TradeFilter.BUY, TradeFilter.SELL, TradeFilter.DIVIDEND)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        filters.forEach { filter ->
            GainfulFilterChip(
                label =
                    stringResource(
                        when (filter) {
                            TradeFilter.ALL -> Res.string.filter_all
                            TradeFilter.BUY -> Res.string.buy
                            TradeFilter.SELL -> Res.string.sell
                            TradeFilter.DIVIDEND -> Res.string.dividend
                        },
                    ),
                count = countFor(state.transactions, filter),
                isSelected = state.tradeFilter == filter,
                onClick = { onIntent(StockDetailIntent.SelectTradeFilter(filter)) },
            )
        }
    }
}

private fun countFor(
    transactions: List<Transaction>,
    filter: TradeFilter,
): Int =
    when (filter) {
        TradeFilter.ALL -> transactions.size
        TradeFilter.BUY -> transactions.count { it.type == TransactionType.BUY }
        TradeFilter.SELL -> transactions.count { it.type == TransactionType.SELL }
        TradeFilter.DIVIDEND -> transactions.count { it.type == TransactionType.DIVIDEND }
    }

@Composable
private fun TradeRow(
    trade: Transaction,
    timeZone: TimeZone,
    currentPrice: Double,
    hasQuote: Boolean,
    expanded: Boolean,
    isHighlighted: Boolean,
    flashProgress: () -> Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isDividend = trade.type == TransactionType.DIVIDEND
    val colors = MaterialTheme.colorScheme
    val rowShape = MaterialTheme.shapes.medium
    val accentColor =
        when (trade.type) {
            TransactionType.BUY -> gainColor
            TransactionType.SELL -> lossColor
            TransactionType.DIVIDEND -> colors.primary
        }
    val accentBackground =
        when (trade.type) {
            TransactionType.BUY -> gainDimColor
            TransactionType.SELL -> lossDimColor
            TransactionType.DIVIDEND -> colors.primaryContainer
        }
    val badge =
        when (trade.type) {
            TransactionType.BUY -> stringResource(Res.string.buy_badge)
            TransactionType.SELL -> stringResource(Res.string.sell_badge)
            TransactionType.DIVIDEND -> stringResource(Res.string.dividend_badge)
        }
    val title =
        when (trade.type) {
            TransactionType.BUY -> stringResource(Res.string.buy_quantity, trade.quantity.toInt())
            TransactionType.SELL -> stringResource(Res.string.sell_quantity, trade.quantity.toInt())
            TransactionType.DIVIDEND -> stringResource(Res.string.cash_dividend)
        }
    val meta =
        if (isDividend) {
            stringResource(Res.string.dividend_income)
        } else {
            stringResource(
                Res.string.trade_meta,
                trade.price.formatLocalized(),
                trade.quantity.toInt().toString(),
            )
        }
    val pnl = trade.currentPricePnl(currentPrice)
    val pnlColor =
        when {
            isDividend -> colors.primary
            !hasQuote -> colors.onSurfaceVariant
            pnl >= 0.0 -> gainColor
            else -> lossColor
        }
    Column(
        modifier =
            modifier
                .clip(rowShape)
                .drawBehind {
                    // The highlight animation is read in the draw phase so the 1.4s flash does
                    // not recompose the card or its rows on every frame.
                    val flash = if (isHighlighted) flashProgress() else 0f
                    val borderColor =
                        when {
                            isHighlighted -> lerp(colors.outlineVariant.copy(alpha = 0.82f), colors.primary.copy(alpha = 0.72f), flash)
                            expanded -> colors.primary.copy(alpha = 0.30f)
                            else -> colors.outlineVariant.copy(alpha = 0.82f)
                        }
                    val backgroundColor =
                        when {
                            isHighlighted -> lerp(colors.surfaceContainerHigh.copy(alpha = 0.55f), colors.surfaceContainerHigh, flash)
                            expanded -> colors.surfaceContainerHigh
                            else -> colors.surfaceContainerHigh.copy(alpha = 0.55f)
                        }
                    val corner = CornerRadius(rowShape.topStart.toPx(size, this))
                    drawRoundRect(color = backgroundColor, cornerRadius = corner)
                    val stroke = 1.dp.toPx()
                    drawRoundRect(
                        color = borderColor,
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = corner,
                        style = Stroke(width = stroke),
                    )
                }
                .then(if (isDividend) Modifier else Modifier.clickable(onClick = onClick))
                .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(accentBackground),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = trade.tradeDate.formatLocalizedDate(timeZone),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text =
                        stringResource(
                            if (isDividend) Res.string.dividend_income else Res.string.current_price_pnl,
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isDividend || hasQuote) pnl.formatSigned() else "--",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = pnlColor,
                    maxLines = 1,
                )
            }
        }

        if (expanded && !isDividend) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.outlineVariant))
            Spacer(modifier = Modifier.height(8.dp))
            val priceDifference =
                if (trade.type == TransactionType.BUY) currentPrice - trade.price else trade.price - currentPrice
            val priceChangePercent =
                if (trade.price > 0.0) (currentPrice - trade.price) / trade.price * 100 else 0.0
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TradeDetailCell(
                    label = stringResource(Res.string.fee),
                    value = trade.fee.formatLocalized(),
                    modifier = Modifier.weight(1f),
                )
                TradeDetailCell(
                    label = stringResource(Res.string.amount),
                    value = trade.amount.formatLocalized(),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TradeDetailCell(
                    label =
                        stringResource(
                            if (trade.type == TransactionType.SELL) {
                                Res.string.avoided_loss_per_share
                            } else {
                                Res.string.price_difference_per_share
                            },
                        ),
                    value = if (hasQuote) priceDifference.formatSigned() else "--",
                    valueColor =
                        if (!hasQuote) {
                            colors.onSurfaceVariant
                        } else if (priceDifference >= 0) {
                            gainColor
                        } else {
                            lossColor
                        },
                    modifier = Modifier.weight(1f),
                )
                TradeDetailCell(
                    label = stringResource(Res.string.price_vs_trade),
                    value = if (hasQuote) "${priceChangePercent.formatSigned()}%" else "--",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TradeDetailCell(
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
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = valueColor,
            maxLines = 1,
        )
    }
}
