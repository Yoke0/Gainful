package com.yoke.gainful.feature.transactions.overview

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatLocalizedDate
import com.yoke.gainful.common.extensions.formatLocalizedTime
import com.yoke.gainful.common.time.TimeSnapshot
import com.yoke.gainful.designsystem.components.ConfirmDialog
import com.yoke.gainful.designsystem.components.GainfulBottomSheet
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.cashSign
import com.yoke.gainful.ui.displayColor
import com.yoke.gainful.ui.displayDimColor
import com.yoke.gainful.ui.displayLabel
import com.yoke.gainful.ui.formatShares
import gainful.core.ui.generated.resources.cancel
import gainful.core.ui.generated.resources.delete
import gainful.core.ui.generated.resources.trade_fee_label
import gainful.core.ui.generated.resources.trade_price_label
import gainful.core.ui.generated.resources.trade_shares_value_format
import gainful.feature.transactions.generated.resources.Res
import gainful.feature.transactions.generated.resources.close
import gainful.feature.transactions.generated.resources.delete_dialog_message
import gainful.feature.transactions.generated.resources.delete_dialog_title
import gainful.feature.transactions.generated.resources.detail_dividend_amount
import gainful.feature.transactions.generated.resources.detail_dividend_date
import gainful.feature.transactions.generated.resources.detail_trade_amount
import gainful.feature.transactions.generated.resources.detail_trade_date
import gainful.feature.transactions.generated.resources.detail_trade_quantity
import gainful.feature.transactions.generated.resources.detail_trade_time
import gainful.feature.transactions.generated.resources.detail_transaction_kicker
import org.jetbrains.compose.resources.stringResource
import gainful.core.ui.generated.resources.Res as UiRes

@Composable
internal fun TransactionDetailSheet(
    item: TransactionItem,
    time: TimeSnapshot,
    onDismiss: () -> Unit,
    onDelete: (String) -> Unit,
) {
    var showDeleteConfirm by remember(item.id) { mutableStateOf(false) }
    var pendingDelete by remember(item.id) { mutableStateOf(false) }
    var closeRequested by remember(item.id) { mutableStateOf(false) }

    GainfulBottomSheet(
        dismissRequested = closeRequested || pendingDelete,
        onDismissRequest = { if (pendingDelete) onDelete(item.id) else onDismiss() },
        header = { TransactionSheetTitle(item = item) },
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
                    onClick = { closeRequested = true },
                )
                PrimaryButton(
                    label = stringResource(UiRes.string.delete),
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                    height = 48.dp,
                    onClick = { showDeleteConfirm = true },
                )
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TransactionHero(item = item)
            DetailGrid(item = item, time = time)
        }
    }

    if (showDeleteConfirm) {
        DeleteConfirmDialog(
            item = item,
            onConfirm = {
                showDeleteConfirm = false
                pendingDelete = true
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}

@Composable
private fun TransactionSheetTitle(item: TransactionItem) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.detail_transaction_kicker),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = if (item.pinYin.isBlank()) item.code else "${item.code} · ${item.pinYin}",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * Amount hero: the signed cash flow carries the visual weight on the start edge, the transaction
 * type sits in a tinted pill on the end edge. When both cannot share one line (narrow sheet or
 * large font scale) the pill moves below the amount instead of truncating the amount.
 */
@Composable
private fun TransactionHero(item: TransactionItem) {
    val amountText = "${item.type.cashSign()}${item.amount.formatLocalized()}"
    val typeText = item.type.displayLabel()
    val amountColor = item.type.displayColor()
    val amountStyle = MaterialTheme.typography.displaySmall
    val badgeStyle = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val badgePadding = with(density) { 16.dp.roundToPx() }
    val lineGap = with(density) { 12.dp.roundToPx() }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // Text shaping is expensive and the inputs rarely change; cache it per width/amount.
        val stacked =
            remember(
                amountText,
                typeText,
                constraints.maxWidth,
                density,
                amountStyle,
                badgeStyle,
            ) {
                val amountWidth =
                    measurer.measure(amountText, amountStyle, maxLines = 1, softWrap = false).size.width
                val badgeWidth =
                    measurer.measure(typeText, badgeStyle, maxLines = 1, softWrap = false).size.width +
                        badgePadding
                amountWidth + lineGap + badgeWidth > constraints.maxWidth
            }

        if (stacked) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HeroAmount(
                    text = amountText,
                    color = amountColor,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TransactionTypePill(type = item.type)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                HeroAmount(
                    text = amountText,
                    color = amountColor,
                    modifier = Modifier.weight(1f, fill = false),
                )
                TransactionTypePill(type = item.type)
            }
        }
    }
}

@Composable
private fun HeroAmount(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.displaySmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun TransactionTypePill(type: TransactionType) {
    val shape = MaterialTheme.shapes.extraSmall
    Text(
        text = type.displayLabel(),
        style = MaterialTheme.typography.labelMedium,
        color = type.displayColor(),
        maxLines = 1,
        modifier =
            Modifier
                .clip(shape)
                .background(type.displayDimColor())
                .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun DetailGrid(
    item: TransactionItem,
    time: TimeSnapshot,
) {
    val timeZone = time.timeZone
    val cells =
        if (item.type == TransactionType.DIVIDEND) {
            listOf(
                stringResource(Res.string.detail_dividend_amount) to item.amount.formatLocalized(),
                stringResource(Res.string.detail_dividend_date) to item.tradeDate.formatLocalizedDate(timeZone),
            )
        } else {
            listOf(
                stringResource(UiRes.string.trade_price_label) to item.price.formatLocalized(),
                stringResource(Res.string.detail_trade_quantity) to
                    stringResource(UiRes.string.trade_shares_value_format, item.quantity.formatShares()),
                stringResource(Res.string.detail_trade_amount) to item.amount.formatLocalized(),
                stringResource(UiRes.string.trade_fee_label) to item.fee.formatLocalized(),
                stringResource(Res.string.detail_trade_date) to item.tradeDate.formatLocalizedDate(timeZone),
                stringResource(Res.string.detail_trade_time) to item.tradeDate.formatLocalizedTime(timeZone),
            )
        }

    MetricGrid(cells = cells)
}

@Composable
private fun MetricGrid(cells: List<Pair<String, String>>) {
    val fontScale = LocalDensity.current.fontScale
    val shape = MaterialTheme.shapes.medium

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // Three columns while every value fits and the cells fill whole rows; narrow sheets and
        // large font scales drop to two columns instead of ellipsizing amounts and dates.
        val columns = if (fontScale > 1.2f || maxWidth < 300.dp || cells.size % 3 != 0) 2 else 3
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
                MetricRow(cells = row, columns = columns)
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
    cells: List<Pair<String, String>>,
    columns: Int,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
    ) {
        repeat(columns) { index ->
            if (index > 0) {
                Box(
                    modifier =
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
            val cell = cells.getOrNull(index)
            if (cell == null) {
                Spacer(modifier = Modifier.weight(1f))
            } else {
                MetricCell(
                    label = cell.first,
                    value = cell.second,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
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
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DeleteConfirmDialog(
    item: TransactionItem,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        title = stringResource(Res.string.delete_dialog_title),
        confirmText = stringResource(UiRes.string.delete),
        dismissText = stringResource(UiRes.string.cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.delete_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "${item.name} · ${item.type.displayLabel()} ${item.amount.formatLocalized()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}
