package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.components.GainfulBottomSheet
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.gainDimColor
import com.yoke.gainful.ui.lossColor
import com.yoke.gainful.ui.lossDimColor
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.close
import gainful.feature.holdings.generated.resources.view_stock_detail
import org.jetbrains.compose.resources.stringResource

internal data class HoldingSheetData(
    val kicker: String,
    val name: String,
    val code: String,
    val price: Double,
    val changeAmount: Double,
    val changePercent: Double,
    val hasQuote: Boolean,
    val cells: List<DetailCell>,
    val note: String,
)

internal data class DetailCell(
    val label: String,
    val value: String,
    val color: Color = TextPrimary,
)

private val SheetCardShape = RoundedCornerShape(14.dp)

@Composable
internal fun HoldingDetailSheet(
    data: HoldingSheetData,
    transactions: List<Transaction>,
    onDismiss: () -> Unit,
    onViewStock: () -> Unit,
) {
    var dismissRequested by remember { mutableStateOf(false) }

    GainfulBottomSheet(
        onDismissRequest = onDismiss,
        dismissRequested = dismissRequested,
        header = { SheetTitle(data = data) },
        footer = {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.close),
                    modifier = Modifier.width(82.dp),
                    fontSize = 13.sp,
                    height = 44.dp,
                    onClick = { dismissRequested = true },
                )
                PrimaryButton(
                    label = stringResource(Res.string.view_stock_detail),
                    modifier = Modifier.weight(1f),
                    fontSize = 13.sp,
                    height = 44.dp,
                    onClick = onViewStock,
                )
            }
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PriceHero(data = data)
            Spacer(modifier = Modifier.height(16.dp))
            DetailMetricGrid(cells = data.cells)
            Spacer(modifier = Modifier.height(12.dp))
            TradePnlChart(
                trades = transactions,
                currentPrice = if (data.hasQuote) data.price else 0.0,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = data.note,
                fontSize = 10.sp,
                lineHeight = 15.sp,
                color = TextMuted,
            )
        }
    }
}

@Composable
private fun SheetTitle(data: HoldingSheetData) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = data.kicker,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Gold,
            letterSpacing = 1.6.sp,
        )
        Text(
            text = data.name,
            fontSize = 20.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text = data.code,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontFamily = FontFamily.Monospace,
            color = TextMuted,
            letterSpacing = 0.2.sp,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

private val PriceTextStyle =
    TextStyle(
        fontSize = 30.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = (-1).sp,
    )

private val ChangeTextStyle =
    TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
    )

/**
 * Quote hero: the price carries the visual weight on the start edge, the change sits in a tinted
 * pill on the end edge. When both cannot share one line (narrow sheet or large font scale) the
 * change moves below the price instead of truncating the quote.
 */
@Composable
private fun PriceHero(data: HoldingSheetData) {
    val isGain = data.changeAmount >= 0
    val changeColor = if (isGain) gainColor else lossColor
    val changeBackground = if (isGain) gainDimColor else lossDimColor
    val priceText = if (data.hasQuote) data.price.formatLocalized() else "--"
    val changeText = "${data.changeAmount.formatSigned()}  ${data.changePercent.formatSigned()}%"

    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val badgePadding = with(density) { 16.dp.roundToPx() }
    val lineGap = with(density) { 12.dp.roundToPx() }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // Text shaping is expensive and the inputs rarely change; cache it per width/quote.
        val stacked =
            remember(priceText, changeText, data.hasQuote, constraints.maxWidth, density) {
                val priceWidth = measurer.measure(priceText, PriceTextStyle, maxLines = 1, softWrap = false).size.width
                val changeWidth =
                    if (data.hasQuote) {
                        measurer.measure(changeText, ChangeTextStyle, maxLines = 1, softWrap = false).size.width +
                            badgePadding
                    } else {
                        measurer.measure("--", ChangeTextStyle, maxLines = 1, softWrap = false).size.width
                    }
                priceWidth + lineGap + changeWidth > constraints.maxWidth
            }

        if (stacked) {
            Column(modifier = Modifier.fillMaxWidth()) {
                PriceValue(
                    text = priceText,
                    hasQuote = data.hasQuote,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    ChangeValue(
                        hasQuote = data.hasQuote,
                        text = changeText,
                        color = changeColor,
                        background = changeBackground,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                PriceValue(
                    text = priceText,
                    hasQuote = data.hasQuote,
                    modifier = Modifier.weight(1f, fill = false),
                )
                ChangeValue(
                    hasQuote = data.hasQuote,
                    text = changeText,
                    color = changeColor,
                    background = changeBackground,
                )
            }
        }
    }
}

@Composable
private fun PriceValue(
    text: String,
    hasQuote: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = PriceTextStyle,
        color = if (hasQuote) TextPrimary else TextMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun ChangeValue(
    hasQuote: Boolean,
    text: String,
    color: Color,
    background: Color,
) {
    if (hasQuote) {
        Text(
            text = text,
            style = ChangeTextStyle,
            color = color,
            maxLines = 1,
            modifier =
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(background)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    } else {
        Text(
            text = "--",
            style = ChangeTextStyle,
            color = TextMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun DetailMetricGrid(
    cells: List<DetailCell>,
) {
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // Three columns only while every value fits; narrow sheets and large font scales drop to
        // two columns instead of ellipsizing amounts and dates.
        val columns = if (fontScale > 1.2f || maxWidth < 300.dp) 2 else 3
        val rows = cells.chunked(columns)

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(SheetCardShape)
                    .border(1.dp, Border, SheetCardShape)
                    .background(Surface.copy(alpha = 0.54f)),
        ) {
            rows.forEachIndexed { index, row ->
                MetricRow(cells = row)
                if (index != rows.lastIndex) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Border.copy(alpha = 0.72f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricRow(
    cells: List<DetailCell>,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
    ) {
        cells.forEachIndexed { index, cell ->
            DetailMetricCell(
                cell = cell,
                modifier = Modifier.weight(1f),
            )
            if (index != cells.lastIndex) {
                Box(
                    modifier =
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(Border.copy(alpha = 0.72f)),
                )
            }
        }
    }
}

@Composable
private fun DetailMetricCell(
    cell: DetailCell,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier.padding(
                horizontal = 9.dp,
                vertical = 11.dp,
            ),
    ) {
        Text(
            text = cell.label,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = cell.value,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = cell.color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
