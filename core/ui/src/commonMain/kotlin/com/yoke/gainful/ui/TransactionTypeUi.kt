package com.yoke.gainful.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDim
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
        TransactionType.DIVIDEND -> Gold
    }

@Composable
fun TransactionType.displayDimColor(): Color =
    when (this) {
        TransactionType.BUY -> gainDimColor
        TransactionType.SELL -> lossDimColor
        TransactionType.DIVIDEND -> GoldDim
    }

/** Cash-flow sign: money leaving the account on buys, money coming in otherwise. */
fun TransactionType.cashSign(): String = if (this == TransactionType.BUY) "-" else "+"

@Composable
fun TransactionTypeBadge(
    type: TransactionType,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(type.displayDimColor())
                .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = type.displayLabel(),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = type.displayColor(),
            maxLines = 1,
        )
    }
}
