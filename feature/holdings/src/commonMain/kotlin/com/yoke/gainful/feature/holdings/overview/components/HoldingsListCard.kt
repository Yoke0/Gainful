package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.yoke.gainful.ui.StockRow
import com.yoke.gainful.ui.StockRowData
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.view_detail_content_description
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun HoldingsListCard(
    rows: List<StockRowData>,
    onRowClick: (StockRowData) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (rows.isEmpty()) return

    val shape = MaterialTheme.shapes.large
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        rows.forEachIndexed { index, row ->
            StockRow(
                data = row,
                showDivider = index != rows.lastIndex,
                onClick = { onRowClick(row) },
                onClickLabel = stringResource(Res.string.view_detail_content_description, row.name),
            )
        }
    }
}
