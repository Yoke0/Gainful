package com.yoke.gainful.feature.transactions.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatLocalizedDate
import com.yoke.gainful.common.extensions.formatLocalizedTime
import com.yoke.gainful.designsystem.components.ConfirmDialog
import com.yoke.gainful.designsystem.components.GainfulBottomSheet
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.GainRed
import com.yoke.gainful.designsystem.theme.RedDim
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.TransactionTypeBadge
import com.yoke.gainful.ui.cashSign
import com.yoke.gainful.ui.displayColor
import com.yoke.gainful.ui.displayLabel
import com.yoke.gainful.ui.formatShares
import gainful.core.designsystem.generated.resources.ic_trash
import gainful.core.ui.generated.resources.cancel
import gainful.core.ui.generated.resources.delete
import gainful.core.ui.generated.resources.trade_fee_label
import gainful.core.ui.generated.resources.trade_price_label
import gainful.core.ui.generated.resources.trade_shares_value_format
import gainful.feature.transactions.generated.resources.Res
import gainful.feature.transactions.generated.resources.delete_dialog_message
import gainful.feature.transactions.generated.resources.delete_dialog_title
import gainful.feature.transactions.generated.resources.detail_dividend_amount
import gainful.feature.transactions.generated.resources.detail_dividend_cash
import gainful.feature.transactions.generated.resources.detail_dividend_date
import gainful.feature.transactions.generated.resources.detail_dividend_type
import gainful.feature.transactions.generated.resources.detail_status
import gainful.feature.transactions.generated.resources.detail_status_received
import gainful.feature.transactions.generated.resources.detail_trade_amount
import gainful.feature.transactions.generated.resources.detail_trade_date
import gainful.feature.transactions.generated.resources.detail_trade_quantity
import gainful.feature.transactions.generated.resources.detail_trade_time
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes
import gainful.core.ui.generated.resources.Res as UiRes

@Composable
internal fun TransactionDetailSheet(
    item: TransactionItem,
    onDismiss: () -> Unit,
    onDelete: (String) -> Unit,
) {
    var showDeleteConfirm by remember(item.id) { mutableStateOf(false) }
    var pendingDelete by remember(item.id) { mutableStateOf(false) }

    GainfulBottomSheet(
        dismissRequested = pendingDelete,
        onDismissRequest = { if (pendingDelete) onDelete(item.id) else onDismiss() },
        header = {
            Column {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    TransactionTypeBadge(type = item.type)
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = if (item.pinYin.isBlank()) item.code else "${item.code} · ${item.pinYin}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted,
                )
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = item.type.cashSign(),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = item.type.displayColor(),
                    )
                    Text(
                        text = item.amount.formatLocalized(),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = item.type.displayColor(),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Spacer(modifier = Modifier.height(7.dp))
                Text(
                    text = "${item.tradeDate.formatLocalizedDate()} ${item.tradeDate.formatLocalizedTime()}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted,
                )
            }

            DetailGrid(item = item)

            DeleteButton(onClick = { showDeleteConfirm = true })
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
private fun DetailGrid(item: TransactionItem) {
    val cells =
        if (item.type == TransactionType.DIVIDEND) {
            listOf(
                stringResource(Res.string.detail_dividend_type) to stringResource(Res.string.detail_dividend_cash),
                stringResource(Res.string.detail_dividend_amount) to item.amount.formatLocalized(),
                stringResource(Res.string.detail_dividend_date) to item.tradeDate.formatLocalizedDate(),
                stringResource(Res.string.detail_status) to stringResource(Res.string.detail_status_received),
            )
        } else {
            listOf(
                stringResource(UiRes.string.trade_price_label) to item.price.formatLocalized(),
                stringResource(Res.string.detail_trade_quantity) to
                    stringResource(UiRes.string.trade_shares_value_format, item.quantity.formatShares()),
                stringResource(Res.string.detail_trade_amount) to item.amount.formatLocalized(),
                stringResource(UiRes.string.trade_fee_label) to item.fee.formatLocalized(),
                stringResource(Res.string.detail_trade_date) to item.tradeDate.formatLocalizedDate(),
                stringResource(Res.string.detail_trade_time) to item.tradeDate.formatLocalizedTime(),
            )
        }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cells.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, value) ->
                    DetailCell(
                        label = label,
                        value = value,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DetailCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(11.dp)
    Column(
        modifier =
            modifier
                .clip(shape)
                .background(Surface.copy(alpha = 0.58f))
                .border(1.dp, Border, shape)
                .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = TextMuted,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = TextPrimary,
        )
    }
}

@Composable
private fun DeleteButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .clip(shape)
                .background(RedDim)
                .border(1.dp, GainRed.copy(alpha = 0.34f), shape)
                .clickable(onClick = onClick)
                .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_trash),
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = GainRed,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(UiRes.string.delete),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = GainRed,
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
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(Res.string.delete_dialog_message),
                    fontSize = 13.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "${item.name} · ${item.type.displayLabel()} ${item.amount.formatLocalized()}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}
