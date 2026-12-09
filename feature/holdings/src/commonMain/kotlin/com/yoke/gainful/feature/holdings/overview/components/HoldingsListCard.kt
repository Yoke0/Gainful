package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Card

@Composable
internal fun HoldingsListCard(
    rows: List<QuoteRowModel>,
    onRowClick: (QuoteRowModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (rows.isEmpty()) return

    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Card)
                .border(1.dp, Border, shape),
    ) {
        rows.forEachIndexed { index, row ->
            HoldingRow(
                model = row,
                showDivider = index != rows.lastIndex,
                onClick = { onRowClick(row) },
            )
        }
    }
}
