package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import com.yoke.gainful.ui.lossColor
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
        header = {
            Column {
                Text(
                    text = data.kicker,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Gold,
                    letterSpacing = 1.6.sp,
                )
                Text(
                    text = data.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                    modifier = Modifier.padding(top = 7.dp),
                )
                Text(
                    text = data.code,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted,
                    letterSpacing = 0.2.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        footer = {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.close),
                    modifier = Modifier.width(82.dp),
                    fontSize = 13.sp,
                    height = 43.dp,
                    onClick = { dismissRequested = true },
                )
                PrimaryButton(
                    label = stringResource(Res.string.view_stock_detail),
                    modifier = Modifier.weight(1f),
                    fontSize = 13.sp,
                    height = 43.dp,
                    onClick = onViewStock,
                )
            }
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SheetQuote(data = data)
            Spacer(modifier = Modifier.height(13.dp))
            DetailMetricGrid(cells = data.cells)
            Spacer(modifier = Modifier.height(13.dp))
            TradePnlChart(
                trades = transactions,
                currentPrice = if (data.hasQuote) data.price else 0.0,
            )
            Text(
                text = data.note,
                fontSize = 10.sp,
                color = TextMuted,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 11.dp, start = 2.dp, end = 2.dp),
            )
        }
    }
}

@Composable
private fun SheetQuote(data: HoldingSheetData) {
    val changeColor = if (data.changeAmount >= 0) gainColor else lossColor

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 13.dp, bottom = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (data.hasQuote) data.price.formatLocalized() else "--",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = TextPrimary,
                    letterSpacing = (-1).sp,
                )
                Text(
                    text =
                        if (data.hasQuote) {
                            "${data.changeAmount.formatSigned()} ${data.changePercent.formatSigned()}%"
                        } else {
                            "--"
                        },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (data.hasQuote) changeColor else TextMuted,
                    maxLines = 1,
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Border.copy(alpha = 0.7f)),
        )
    }
}

@Composable
private fun DetailMetricGrid(
    cells: List<DetailCell>,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .border(1.dp, Border, shape)
                .background(Surface.copy(alpha = 0.54f)),
    ) {
        MetricRow(cells = cells.take(3))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Border.copy(alpha = 0.72f)),
        )
        MetricRow(cells = cells.drop(3))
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
                vertical = 10.dp,
            ),
    ) {
        Text(
            text = cell.label,
            fontSize = 9.sp,
            color = TextMuted,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = cell.value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = cell.color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
