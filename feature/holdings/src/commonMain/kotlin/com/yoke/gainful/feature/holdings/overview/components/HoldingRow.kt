package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.model.StockTrend
import com.yoke.gainful.ui.Sparkline
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.view_detail_content_description
import org.jetbrains.compose.resources.stringResource

internal data class QuoteRowModel(
    val assetId: String,
    val name: String,
    val code: String,
    val price: Double,
    val changeAmount: Double,
    val changePercent: Double,
    val trends: List<StockTrend>,
    val preClose: Double,
    val hasQuote: Boolean,
)

internal val HoldingRowHeight = 68.dp

@Composable
internal fun HoldingRow(
    model: QuoteRowModel,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val changeColor = if (model.changeAmount >= 0) gainColor else lossColor
    val clickLabel = stringResource(Res.string.view_detail_content_description, model.name)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(HoldingRowHeight)
                .clickable(onClickLabel = clickLabel, onClick = onClick)
                .drawBehind {
                    if (showDivider) {
                        val stroke = 1.dp.toPx()
                        drawLine(
                            color = Border.copy(alpha = 0.68f),
                            start = Offset(0f, size.height - stroke / 2f),
                            end = Offset(size.width, size.height - stroke / 2f),
                            strokeWidth = stroke,
                        )
                    }
                }.padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = model.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = model.code,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = TextMuted,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(
            modifier = Modifier.width(100.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = if (model.hasQuote) model.price.formatLocalized() else "--",
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (model.hasQuote) TextPrimary else TextMuted,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text =
                    if (model.hasQuote) {
                        "${model.changeAmount.formatSigned()} ${model.changePercent.formatSigned()}%"
                    } else {
                        "--"
                    },
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = if (model.hasQuote) changeColor else TextMuted,
                maxLines = 1,
                softWrap = false,
            )
        }

        Box(
            modifier =
                Modifier
                    .width(52.dp)
                    .height(36.dp)
                    .clipToBounds(),
        ) {
            if (model.hasQuote && model.trends.size >= 2 && model.preClose > 0.0) {
                Sparkline(
                    trends = model.trends,
                    preClose = model.preClose,
                    modifier = Modifier.fillMaxSize(),
                    strokeColor = changeColor,
                )
            }
        }
    }
}
