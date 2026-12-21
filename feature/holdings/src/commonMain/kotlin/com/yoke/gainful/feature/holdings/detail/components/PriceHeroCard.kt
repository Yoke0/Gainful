package com.yoke.gainful.feature.holdings.detail.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.feature.holdings.detail.StockDetailUiState
import com.yoke.gainful.model.StockPositionStatus
import com.yoke.gainful.ui.AutoSizeText
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.gainDimColor
import com.yoke.gainful.ui.lossColor
import com.yoke.gainful.ui.lossDimColor
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.closed_positions
import gainful.feature.holdings.generated.resources.day_range
import gainful.feature.holdings.generated.resources.floating_gain
import gainful.feature.holdings.generated.resources.floating_loss
import gainful.feature.holdings.generated.resources.high_price
import gainful.feature.holdings.generated.resources.holding_badge
import gainful.feature.holdings.generated.resources.holding_quantity
import gainful.feature.holdings.generated.resources.low_price
import gainful.feature.holdings.generated.resources.open_price
import gainful.feature.holdings.generated.resources.pre_close
import gainful.feature.holdings.generated.resources.realized_return
import gainful.feature.holdings.generated.resources.unheld
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PriceHeroCard(state: StockDetailUiState.Success) {
    val shape = MaterialTheme.shapes.large
    val colors = MaterialTheme.colorScheme
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surfaceContainer)
                .drawBehind {
                    drawRect(
                        brush =
                            Brush.linearGradient(
                                colors =
                                    listOf(
                                        colors.surfaceContainerHigh,
                                        colors.surfaceContainer,
                                        colors.surface,
                                    ),
                                start = Offset(0f, 0f),
                                end = Offset(size.width, size.height),
                            ),
                    )
                    drawRect(
                        brush =
                            Brush.radialGradient(
                                colors = listOf(colors.primary.copy(alpha = 0.16f), Color.Transparent),
                                center = Offset(size.width, 0f),
                                radius = size.width * 0.72f,
                            ),
                    )
                }.border(1.dp, colors.outlineVariant, shape)
                .padding(16.dp),
    ) {
        HeroBadges(state)
        Spacer(modifier = Modifier.height(12.dp))
        PriceRow(state = state)
        if (state.hasQuote && state.high > state.low) {
            Spacer(modifier = Modifier.height(16.dp))
            DayRange(state)
        }
        Spacer(modifier = Modifier.height(16.dp))
        HeroGrid(state)
    }
}

@Composable
private fun HeroBadges(state: StockDetailUiState.Success) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            when (state.position.status) {
                StockPositionStatus.HOLDING -> {
                    HeroBadge(
                        text =
                            "${stringResource(Res.string.holding_badge)} ${
                                stringResource(Res.string.holding_quantity, state.position.quantity.toInt())
                            }",
                        color = MaterialTheme.colorScheme.primary,
                        background = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.34f),
                    )
                    if (state.hasQuote) {
                        val isGain = state.totalGain >= 0
                        HeroBadge(
                            text =
                                stringResource(
                                    if (isGain) Res.string.floating_gain else Res.string.floating_loss,
                                    "${state.totalGainPercent.formatSigned()}%",
                                ),
                            color = if (isGain) gainColor else lossColor,
                            background = if (isGain) gainDimColor else lossDimColor,
                            borderColor = (if (isGain) gainColor else lossColor).copy(alpha = 0.26f),
                        )
                    }
                }

                StockPositionStatus.CLOSED -> {
                    HeroBadge(
                        text = stringResource(Res.string.closed_positions),
                        color = MaterialTheme.colorScheme.primary,
                        background = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.34f),
                    )
                    val isGain = state.position.realizedGain >= 0
                    HeroBadge(
                        text =
                            stringResource(
                                Res.string.realized_return,
                                "${state.position.realizedGainPercent.formatSigned()}%",
                            ),
                        color = if (isGain) gainColor else lossColor,
                        background = if (isGain) gainDimColor else lossDimColor,
                        borderColor = (if (isGain) gainColor else lossColor).copy(alpha = 0.26f),
                    )
                }

                StockPositionStatus.NONE -> {
                    HeroBadge(
                        text = stringResource(Res.string.unheld),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        background = MaterialTheme.colorScheme.surfaceContainerHigh,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
        if (state.industry.isNotBlank()) {
            HeroBadge(
                text = state.industry,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                background = MaterialTheme.colorScheme.surfaceContainerHigh,
                borderColor = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.widthIn(max = 120.dp),
            )
        }
    }
}

@Composable
private fun HeroBadge(
    text: String,
    color: Color,
    background: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.extraSmall
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .clip(shape)
                .background(background)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun PriceRow(state: StockDetailUiState.Success) {
    val isGain = state.changeAmount >= 0
    val changeColor = if (isGain) gainColor else lossColor
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val priceStyle = MaterialTheme.typography.displayMedium
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.Bottom,
    ) {
        AutoSizeText(
            text = if (state.hasQuote) state.price.formatLocalized() else "--",
            maxFontSize = priceStyle.fontSize,
            minFontSize = MaterialTheme.typography.displaySmall.fontSize,
            style = priceStyle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Start,
            fillWidth = false,
        )
        Text(
            text = if (state.hasQuote) state.changeAmount.formatSigned() else "--",
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            color = if (state.hasQuote) changeColor else muted,
            maxLines = 1,
        )
        Text(
            text = if (state.hasQuote) "${state.changePercent.formatSigned()}%" else "--",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = if (state.hasQuote) changeColor else muted,
            maxLines = 1,
            modifier =
                Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(
                        if (state.hasQuote) {
                            if (isGain) gainDimColor else lossDimColor
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ).padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun DayRange(state: StockDetailUiState.Success) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val colors = MaterialTheme.colorScheme
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = state.low.formatLocalized(),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = muted,
            )
            Text(
                text = stringResource(Res.string.day_range),
                style = MaterialTheme.typography.labelSmall,
                color = muted,
            )
            Text(
                text = state.high.formatLocalized(),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = muted,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        val range = (state.high - state.low).coerceAtLeast(0.0001)
        val fraction = ((state.price - state.low) / range).coerceIn(0.0, 1.0).toFloat()
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(9.dp),
        ) {
            val trackHeight = 4.dp.toPx()
            val centerY = size.height / 2f
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                color = colors.outlineVariant,
                topLeft = Offset(0f, centerY - trackHeight / 2f),
                size = Size(size.width, trackHeight),
                cornerRadius = corner,
            )
            if (fraction > 0f) {
                drawRoundRect(
                    brush =
                        Brush.horizontalGradient(
                            listOf(colors.primary.copy(alpha = 0.18f), colors.primary.copy(alpha = 0.72f)),
                        ),
                    topLeft = Offset(0f, centerY - trackHeight / 2f),
                    size = Size(size.width * fraction, trackHeight),
                    cornerRadius = corner,
                )
            }
            val dotX = size.width * fraction
            drawCircle(
                color = colors.surfaceContainer,
                radius = 4.5.dp.toPx(),
                center = Offset(dotX, centerY),
            )
            drawCircle(
                color = colors.primary,
                radius = 3.5.dp.toPx(),
                center = Offset(dotX, centerY),
            )
        }
    }
}

@Composable
private fun HeroGrid(state: StockDetailUiState.Success) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HeroGridItem(stringResource(Res.string.open_price), if (state.hasQuote) state.open.formatLocalized() else "--", Modifier.weight(1f))
        HeroGridItem(stringResource(Res.string.high_price), if (state.hasQuote) state.high.formatLocalized() else "--", Modifier.weight(1f))
        HeroGridItem(stringResource(Res.string.low_price), if (state.hasQuote) state.low.formatLocalized() else "--", Modifier.weight(1f))
        HeroGridItem(
            stringResource(Res.string.pre_close),
            if (state.hasQuote) state.preClose.formatLocalized() else "--",
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun HeroGridItem(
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
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
