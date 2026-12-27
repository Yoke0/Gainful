package com.yoke.gainful.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatLocalizedDate
import com.yoke.gainful.common.extensions.formatLocalizedMonthDayTime
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.theme.GainfulTheme
import com.yoke.gainful.model.TransactionType
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.trade_fee_label
import gainful.core.ui.generated.resources.trade_shares_value_format
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.stringResource

data class TransactionDisplayItem(
    val name: String,
    val code: String,
    val pinYin: String,
    val type: TransactionType,
    val quantity: Double,
    val price: Double,
    val amount: Double,
    val tradeDate: Long,
)

@Composable
fun TransactionCard(
    item: TransactionDisplayItem,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    isDuplicate: Boolean = false,
    isInvalid: Boolean = false,
    showYear: Boolean = true,
) {
    val enabled = onClick != null

    val borderColor =
        when {
            isInvalid -> MaterialTheme.colorScheme.primary
            isDuplicate -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.outlineVariant
        }
    val shape = MaterialTheme.shapes.medium

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors =
                            listOf(
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
                                MaterialTheme.colorScheme.surfaceContainer,
                            ),
                    ),
                ).border(1.dp, borderColor, shape)
                .gainfulClickable(
                    shape = shape,
                    enabled = enabled,
                    onClick = { onClick?.invoke() },
                ).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        TransactionCardHeader(item = item, showYear = showYear)

        if (item.type != TransactionType.DIVIDEND) {
            Spacer(modifier = Modifier.height(9.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
            )
            Spacer(modifier = Modifier.height(8.dp))

            TransactionCardBottomRow(item = item)
        }
    }
}

@Composable
private fun TransactionCardHeader(item: TransactionDisplayItem, showYear: Boolean) {
    val timeZone = LocalTimeZone.current
    val amount = "${item.type.cashSign()}${item.amount.formatLocalized()}"
    val date =
        if (showYear) {
            item.tradeDate.formatLocalizedDate(timeZone)
        } else {
            item.tradeDate.formatLocalizedMonthDayTime(timeZone)
        }
    val amountStyle =
        MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace)
    val dateStyle =
        MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        // Text shaping is expensive; cache it per (amount, date, width, density) instead of
        // re-measuring on every row recomposition.
        val useStackedLayout =
            remember(amount, date, constraints.maxWidth, density, amountStyle, dateStyle) {
                val amountWidth =
                    measurer.measure(
                        AnnotatedString(amount),
                        style = amountStyle,
                        softWrap = false,
                    ).size.width
                val dateWidth =
                    measurer.measure(
                        AnnotatedString(date),
                        style = dateStyle,
                        softWrap = false,
                    ).size.width
                val identityWidth = with(density) { (100.dp * density.fontScale).toPx() }
                maxOf(amountWidth, dateWidth) + identityWidth + with(density) { 10.dp.toPx() } > constraints.maxWidth
            }
        if (useStackedLayout) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TransactionIdentity(item = item, modifier = Modifier.fillMaxWidth())
                TransactionCash(item = item, amount = amount, date = date)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                TransactionIdentity(item = item, modifier = Modifier.weight(1f))
                TransactionCash(item = item, amount = amount, date = date)
            }
        }
    }
}

@Composable
private fun TransactionIdentity(item: TransactionDisplayItem, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            TransactionTypeBadge(type = item.type)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (item.pinYin.isBlank()) item.code else "${item.code} · ${item.pinYin}",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TransactionCash(item: TransactionDisplayItem, amount: String, date: String) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = amount,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            color = item.type.displayColor(),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = date,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TransactionCardBottomRow(item: TransactionDisplayItem) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text =
                "${stringResource(Res.string.trade_shares_value_format, item.quantity.formatShares())} × " +
                    item.price.formatLocalized(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "${stringResource(Res.string.trade_fee_label)} ${item.fee().formatLocalized()}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Preserve fractional/imported quantities instead of truncating them to Int. */
fun Double.formatShares(): String =
    if (isFinite() && this == toLong().toDouble()) toLong().toString() else toString()

private fun TransactionDisplayItem.fee(): Double =
    when (type) {
        TransactionType.BUY -> amount - price * quantity
        TransactionType.SELL -> price * quantity - amount
        TransactionType.DIVIDEND -> 0.0
    }

@Preview
@Composable
private fun TransactionCardPreview() {
    val tradeDate =
        LocalDateTime(2026, 1, 1, 10, 0, 0)
            .toInstant(TimeZoneContext.System.get("Asia/Shanghai"), TransitionHandler.USE_OFFSET_BEFORE)
            .toEpochMilliseconds()

    GainfulTheme {
        Column(
            modifier =
                Modifier
                    .padding(16.dp)
                    .background(MaterialTheme.colorScheme.background),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TransactionCard(
                item =
                    TransactionDisplayItem(
                        name = "Kweichow Moutai",
                        code = "600519",
                        pinYin = "GZMT",
                        type = TransactionType.BUY,
                        quantity = 100.0,
                        price = 1800.00,
                        amount = 180500.00,
                        tradeDate = tradeDate,
                    ),
                onClick = {},
            )
            TransactionCard(
                item =
                    TransactionDisplayItem(
                        name = "Kweichow Moutai",
                        code = "600519",
                        pinYin = "GZMT",
                        type = TransactionType.SELL,
                        quantity = 100.0,
                        price = 1850.00,
                        amount = 184500.00,
                        tradeDate = tradeDate,
                    ),
                onClick = {},
            )
            TransactionCard(
                item =
                    TransactionDisplayItem(
                        name = "Kweichow Moutai",
                        code = "600519",
                        pinYin = "GZMT",
                        type = TransactionType.DIVIDEND,
                        quantity = 0.0,
                        price = 0.0,
                        amount = 200.00,
                        tradeDate = tradeDate,
                    ),
                onClick = {},
            )
        }
    }
}
