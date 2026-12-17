package com.yoke.gainful.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatLocalizedDate
import com.yoke.gainful.common.extensions.formatLocalizedMonthDayTime
import com.yoke.gainful.designsystem.components.ConfirmDialog
import com.yoke.gainful.designsystem.theme.GainfulTheme
import com.yoke.gainful.model.TransactionType
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.cancel
import gainful.core.ui.generated.resources.confirm_delete
import gainful.core.ui.generated.resources.delete
import gainful.core.ui.generated.resources.delete_confirm_suffix
import gainful.core.ui.generated.resources.delete_confirm_text
import gainful.core.ui.generated.resources.dividend_cash_label
import gainful.core.ui.generated.resources.dividend_received_label
import gainful.core.ui.generated.resources.trade_fee_label
import gainful.core.ui.generated.resources.trade_shares_value_format
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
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
    onDelete: (() -> Unit)? = null,
    isDuplicate: Boolean = false,
    isInvalid: Boolean = false,
    showYear: Boolean = true,
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.99f else 1f, label = "cardScale")

    if (showDeleteDialog) {
        TransactionDeleteDialog(
            item = item,
            onConfirm = {
                showDeleteDialog = false
                onDelete?.invoke()
            },
            onDismiss = { showDeleteDialog = false },
        )
    }

    val borderColor =
        when {
            isInvalid -> MaterialTheme.colorScheme.primary
            isDuplicate -> MaterialTheme.colorScheme.error
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
            else -> MaterialTheme.colorScheme.outlineVariant
        }
    val shape = MaterialTheme.shapes.medium

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                // Press feedback is read in the draw phase.
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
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
                .combinedClickable(
                    enabled = onClick != null || onDelete != null,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onClick?.invoke() },
                    onLongClick = if (onDelete != null) ({ showDeleteDialog = true }) else null,
                ).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        TransactionCardHeader(item = item, showYear = showYear)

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

@Composable
private fun TransactionCardHeader(item: TransactionDisplayItem, showYear: Boolean) {
    val amount = "${item.type.cashSign()}${item.amount.formatLocalized()}"
    val date = if (showYear) item.tradeDate.formatLocalizedDate() else item.tradeDate.formatLocalizedMonthDayTime()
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
        horizontalArrangement =
            if (item.type == TransactionType.DIVIDEND) Arrangement.spacedBy(4.dp) else Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (item.type == TransactionType.DIVIDEND) {
            Text(
                text = stringResource(Res.string.dividend_cash_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = " · ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.dividend_received_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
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

@Composable
private fun TransactionDeleteDialog(
    item: TransactionDisplayItem,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        title = stringResource(Res.string.confirm_delete),
        confirmText = stringResource(Res.string.delete),
        dismissText = stringResource(Res.string.cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(Res.string.delete_confirm_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TransactionTypeBadge(type = item.type)
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = stringResource(Res.string.delete_confirm_suffix),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}

@Preview
@Composable
private fun TransactionCardPreview() {
    val tradeDate =
        LocalDateTime(2026, 1, 1, 10, 0, 0)
            .toInstant(TimeZone.currentSystemDefault())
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
