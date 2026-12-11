package com.yoke.gainful.feature.holdings.detail.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.CardTop
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDim
import com.yoke.gainful.designsystem.theme.GoldLight
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.feature.holdings.detail.StockDetailUiState
import com.yoke.gainful.model.StockPositionStatus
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

private val HeroShape = RoundedCornerShape(14.dp)

@Composable
internal fun PriceHeroCard(state: StockDetailUiState.Success) {
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(HeroShape)
                .background(Card)
                .drawBehind {
                    drawRect(
                        brush =
                            Brush.linearGradient(
                                colors = listOf(CardTop, Card, Surface),
                                start = Offset(0f, 0f),
                                end = Offset(size.width, size.height),
                            ),
                    )
                    drawRect(
                        brush =
                            Brush.radialGradient(
                                colors = listOf(Gold.copy(alpha = 0.16f), Color.Transparent),
                                center = Offset(size.width, 0f),
                                radius = size.width * 0.72f,
                            ),
                    )
                }.border(1.dp, Border, HeroShape),
    ) {
        val compact = maxWidth < 300.dp
        Column(modifier = Modifier.padding(16.dp)) {
            HeroBadges(state)
            Spacer(modifier = Modifier.height(13.dp))
            PriceRow(state = state, compact = compact)
            if (state.hasQuote && state.high > state.low) {
                Spacer(modifier = Modifier.height(15.dp))
                DayRange(state)
            }
            Spacer(modifier = Modifier.height(16.dp))
            HeroGrid(state)
        }
    }
}

@Composable
private fun HeroBadges(state: StockDetailUiState.Success) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (state.position.status) {
            StockPositionStatus.HOLDING -> {
                HeroBadge(
                    text =
                        "${stringResource(Res.string.holding_badge)} ${
                            stringResource(Res.string.holding_quantity, state.position.quantity.toInt())
                        }",
                    color = GoldLight,
                    background = GoldDim,
                    borderColor = Gold.copy(alpha = 0.34f),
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
                    color = GoldLight,
                    background = GoldDim,
                    borderColor = Gold.copy(alpha = 0.34f),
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
                    color = TextSecondary,
                    background = Surface.copy(alpha = 0.62f),
                    borderColor = Border,
                )
            }
        }
    }
}

@Composable
private fun HeroBadge(
    text: String,
    color: Color,
    background: Color,
    borderColor: Color,
) {
    Text(
        text = text,
        fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(background)
                .border(1.dp, borderColor, RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun PriceRow(
    state: StockDetailUiState.Success,
    compact: Boolean,
) {
    val isGain = state.changeAmount >= 0
    val changeColor = if (isGain) gainColor else lossColor
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
    ) {
        Text(
            text = if (state.hasQuote) state.price.formatLocalized() else "--",
            fontSize = if (compact) 31.sp else 34.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            color = TextPrimary,
            maxLines = 1,
        )
        Text(
            text = if (state.hasQuote) state.changeAmount.formatSigned() else "--",
            fontSize = if (compact) 14.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = if (state.hasQuote) changeColor else TextMuted,
            maxLines = 1,
        )
        Text(
            text = if (state.hasQuote) "${state.changePercent.formatSigned()}%" else "--",
            fontSize = if (compact) 10.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = if (state.hasQuote) changeColor else TextMuted,
            maxLines = 1,
            modifier =
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        if (state.hasQuote) {
                            if (isGain) gainDimColor else lossDimColor
                        } else {
                            Surface.copy(alpha = 0.62f)
                        },
                    ).padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun DayRange(state: StockDetailUiState.Success) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = state.low.formatLocalized(),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = TextMuted,
            )
            Text(
                text = stringResource(Res.string.day_range),
                fontSize = 9.sp,
                color = TextMuted,
            )
            Text(
                text = state.high.formatLocalized(),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = TextMuted,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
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
                color = Color.White.copy(alpha = 0.055f),
                topLeft = Offset(0f, centerY - trackHeight / 2f),
                size = Size(size.width, trackHeight),
                cornerRadius = corner,
            )
            if (fraction > 0f) {
                drawRoundRect(
                    brush =
                        Brush.horizontalGradient(
                            listOf(Gold.copy(alpha = 0.18f), Gold.copy(alpha = 0.72f)),
                        ),
                    topLeft = Offset(0f, centerY - trackHeight / 2f),
                    size = Size(size.width * fraction, trackHeight),
                    cornerRadius = corner,
                )
            }
            val dotX = size.width * fraction
            drawCircle(
                color = Card,
                radius = 4.5.dp.toPx(),
                center = Offset(dotX, centerY),
            )
            drawCircle(
                color = GoldLight,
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
            fontSize = 9.sp,
            color = TextMuted,
            maxLines = 1,
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = TextSecondary,
            maxLines = 1,
        )
    }
}
