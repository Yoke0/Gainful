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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.common.time.TimeSnapshot
import com.yoke.gainful.designsystem.components.GainfulBottomSheet
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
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
    val color: Color? = null,
)

@Composable
internal fun HoldingDetailSheet(
    data: HoldingSheetData,
    transactions: List<Transaction>,
    time: TimeSnapshot,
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
                        .padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.close),
                    modifier = Modifier.width(82.dp),
                    height = 48.dp,
                    onClick = { dismissRequested = true },
                )
                PrimaryButton(
                    label = stringResource(Res.string.view_stock_detail),
                    modifier = Modifier.weight(1f),
                    height = 48.dp,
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
                timeZone = time.timeZone,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = data.note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SheetTitle(data: HoldingSheetData) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = data.kicker,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = data.name,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = data.code,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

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
    val priceStyle = MaterialTheme.typography.displaySmall
    val changeStyle =
        MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace)

    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val badgePadding = with(density) { 16.dp.roundToPx() }
    val lineGap = with(density) { 12.dp.roundToPx() }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // Text shaping is expensive and the inputs rarely change; cache it per width/quote.
        val stacked =
            remember(
                priceText,
                changeText,
                data.hasQuote,
                constraints.maxWidth,
                density,
                priceStyle,
                changeStyle,
            ) {
                val priceWidth = measurer.measure(priceText, priceStyle, maxLines = 1, softWrap = false).size.width
                val changeWidth =
                    if (data.hasQuote) {
                        measurer.measure(changeText, changeStyle, maxLines = 1, softWrap = false).size.width +
                            badgePadding
                    } else {
                        measurer.measure("--", changeStyle, maxLines = 1, softWrap = false).size.width
                    }
                priceWidth + lineGap + changeWidth > constraints.maxWidth
            }

        if (stacked) {
            Column(modifier = Modifier.fillMaxWidth()) {
                PriceValue(
                    text = priceText,
                    hasQuote = data.hasQuote,
                    style = priceStyle,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    ChangeValue(
                        hasQuote = data.hasQuote,
                        text = changeText,
                        color = changeColor,
                        background = changeBackground,
                        style = changeStyle,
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
                    style = priceStyle,
                    modifier = Modifier.weight(1f, fill = false),
                )
                ChangeValue(
                    hasQuote = data.hasQuote,
                    text = changeText,
                    color = changeColor,
                    background = changeBackground,
                    style = changeStyle,
                )
            }
        }
    }
}

@Composable
private fun PriceValue(
    text: String,
    hasQuote: Boolean,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = style,
        color =
            if (hasQuote) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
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
    style: TextStyle,
) {
    if (hasQuote) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            modifier =
                Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(background)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    } else {
        Text(
            text = "--",
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun DetailMetricGrid(
    cells: List<DetailCell>,
) {
    val fontScale = LocalDensity.current.fontScale
    val shape = MaterialTheme.shapes.medium

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // Three columns only while every value fits; narrow sheets and large font scales drop to
        // two columns instead of ellipsizing amounts and dates.
        val columns = if (fontScale > 1.2f || maxWidth < 300.dp) 2 else 3
        val rows = cells.chunked(columns)

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.54f)),
        ) {
            rows.forEachIndexed { index, row ->
                MetricRow(cells = row)
                if (index != rows.lastIndex) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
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
                            .background(MaterialTheme.colorScheme.outlineVariant),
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
                horizontal = 8.dp,
                vertical = 12.dp,
            ),
    ) {
        Text(
            text = cell.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = cell.value,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = cell.color ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
