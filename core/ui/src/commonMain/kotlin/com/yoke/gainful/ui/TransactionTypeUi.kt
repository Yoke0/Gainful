package com.yoke.gainful.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yoke.gainful.model.TransactionType
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.trade_type_buy
import gainful.core.ui.generated.resources.trade_type_dividend
import gainful.core.ui.generated.resources.trade_type_sell
import org.jetbrains.compose.resources.stringResource

@Composable
fun TransactionType.displayLabel(): String =
    when (this) {
        TransactionType.BUY -> stringResource(Res.string.trade_type_buy)
        TransactionType.SELL -> stringResource(Res.string.trade_type_sell)
        TransactionType.DIVIDEND -> stringResource(Res.string.trade_type_dividend)
    }

/** Color used for the type badge text and the cash amount of this transaction. */
@Composable
fun TransactionType.displayColor(): Color =
    when (this) {
        TransactionType.BUY -> gainColor
        TransactionType.SELL -> lossColor
        TransactionType.DIVIDEND -> MaterialTheme.colorScheme.primary
    }

@Composable
fun TransactionType.displayDimColor(): Color =
    when (this) {
        TransactionType.BUY -> gainDimColor
        TransactionType.SELL -> lossDimColor
        TransactionType.DIVIDEND -> MaterialTheme.colorScheme.primaryContainer
    }

/** Cash-flow sign: money leaving the account on buys, money coming in otherwise. */
fun TransactionType.cashSign(): String = if (this == TransactionType.BUY) "-" else "+"

@Composable
fun TransactionTypeBadge(
    type: TransactionType,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.extraSmall
    Text(
        text = type.displayLabel(),
        style = MaterialTheme.typography.labelSmall,
        color = type.displayColor(),
        maxLines = 1,
        modifier =
            modifier
                .clip(shape)
                .background(type.displayDimColor())
                .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
