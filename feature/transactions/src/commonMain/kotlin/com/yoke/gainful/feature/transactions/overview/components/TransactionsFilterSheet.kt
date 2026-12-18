package com.yoke.gainful.feature.transactions.overview.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.GainfulBottomSheet
import com.yoke.gainful.designsystem.components.GainfulFilterChip
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.feature.transactions.overview.TransactionDatePreset
import com.yoke.gainful.feature.transactions.overview.TransactionFilter
import com.yoke.gainful.feature.transactions.overview.TransactionItem
import com.yoke.gainful.feature.transactions.overview.dateFilterLabel
import com.yoke.gainful.feature.transactions.overview.displayLabel
import com.yoke.gainful.feature.transactions.overview.filterLabel
import com.yoke.gainful.feature.transactions.overview.filterTransactions
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.DateRangePickerField
import com.yoke.gainful.ui.DateRangePickerSheet
import gainful.core.designsystem.generated.resources.ic_check
import gainful.core.ui.generated.resources.date_range_label
import gainful.feature.transactions.generated.resources.Res
import gainful.feature.transactions.generated.resources.all
import gainful.feature.transactions.generated.resources.filter_all_stocks
import gainful.feature.transactions.generated.resources.filter_apply
import gainful.feature.transactions.generated.resources.filter_custom_range
import gainful.feature.transactions.generated.resources.filter_reset
import gainful.feature.transactions.generated.resources.filter_stock
import gainful.feature.transactions.generated.resources.filter_subtitle
import gainful.feature.transactions.generated.resources.filter_time
import gainful.feature.transactions.generated.resources.filter_title
import gainful.feature.transactions.generated.resources.filter_type
import gainful.feature.transactions.generated.resources.filter_unlimited
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import gainful.core.designsystem.generated.resources.Res as DsRes
import gainful.core.ui.generated.resources.Res as UiRes

private val TypeFilters = listOf<TransactionType?>(null, TransactionType.BUY, TransactionType.SELL, TransactionType.DIVIDEND)

private data class StockFilterOption(
    val assetId: String,
    val name: String,
    val code: String,
    val pinYin: String,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TransactionsFilterSheet(
    initialFilter: TransactionFilter,
    transactions: List<TransactionItem>,
    onApply: (TransactionFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initialFilter) { mutableStateOf(initialFilter) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    val timeZone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.now().toLocalDateTime(timeZone).date
    val resultCount =
        remember(transactions, draft, today) {
            filterTransactions(transactions, draft, today, timeZone).size
        }
    val dateHint =
        if (draft.datePreset == TransactionDatePreset.CUSTOM) {
            stringResource(Res.string.filter_custom_range)
        } else {
            draft.dateFilterLabel()
        }
    val stocks =
        remember(transactions) {
            transactions
                .map { StockFilterOption(it.assetId, it.name, it.code, it.pinYin) }
                .distinctBy { it.assetId }
                .sortedWith(compareBy({ it.pinYin.ifBlank { it.name } }, { it.name }))
        }
    val selectedStockName =
        draft.assetId?.let { assetId -> stocks.firstOrNull { it.assetId == assetId }?.name } ?: draft.assetId

    GainfulBottomSheet(
        onDismissRequest = onDismiss,
        header = {
            Column {
                Text(
                    text = stringResource(Res.string.filter_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(Res.string.filter_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        footer = {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.filter_reset),
                    modifier = Modifier.width(82.dp),
                    height = 48.dp,
                    onClick = { draft = TransactionFilter() },
                )
                PrimaryButton(
                    label = stringResource(Res.string.filter_apply, resultCount),
                    modifier = Modifier.weight(1f),
                    height = 48.dp,
                    onClick = { onApply(draft) },
                )
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            FilterSection(
                title = stringResource(Res.string.filter_type),
                hint = draft.type.filterLabel(),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TypeFilters.forEach { type ->
                        GainfulFilterChip(
                            label = type.filterLabel(),
                            isSelected = draft.type == type,
                            onClick = { draft = draft.copy(type = type) },
                        )
                    }
                }
            }

            FilterSection(
                title = stringResource(Res.string.filter_time),
                hint = dateHint,
            ) {
                Column {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TransactionDatePreset.entries.forEach { preset ->
                            GainfulFilterChip(
                                label = preset.displayLabel(),
                                isSelected = draft.datePreset == preset,
                                onClick = { draft = draft.copy(datePreset = preset) },
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = draft.datePreset == TransactionDatePreset.CUSTOM,
                        enter = expandVertically(tween(240)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(200)) + fadeOut(tween(140)),
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))
                            DateRangePickerField(
                                label = stringResource(UiRes.string.date_range_label),
                                startDate = draft.customStartDate,
                                endDate = draft.customEndDate,
                                onClick = { showDateRangePicker = true },
                            )
                        }
                    }
                }
            }

            FilterSection(
                title = stringResource(Res.string.filter_stock),
                hint = selectedStockName ?: stringResource(Res.string.all),
            ) {
                StockFilterAllOption(
                    selected = draft.assetId == null,
                    onClick = { draft = draft.copy(assetId = null) },
                )
                if (stocks.isNotEmpty()) {
                    StockFilterGrid(
                        stocks = stocks,
                        selectedAssetId = draft.assetId,
                        onSelect = { assetId -> draft = draft.copy(assetId = assetId) },
                    )
                }
            }
        }
    }

    if (showDateRangePicker) {
        DateRangePickerSheet(
            initialStartDate = draft.customStartDate,
            initialEndDate = draft.customEndDate,
            onRangeSelected = { start, end ->
                draft =
                    draft.copy(
                        datePreset = TransactionDatePreset.CUSTOM,
                        customStartDate = start,
                        customEndDate = end,
                    )
                showDateRangePicker = false
            },
            onDismiss = { showDateRangePicker = false },
            selectableToTodayOnly = false,
        )
    }
}

@Composable
private fun FilterSection(
    title: String,
    hint: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
        content()
    }
}

@Composable
private fun StockFilterAllOption(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(shape)
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                ).border(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape,
                ).clickable(onClick = onClick)
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(Res.string.filter_all_stocks),
            style = MaterialTheme.typography.titleSmall,
            color =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
        )
        Text(
            text = stringResource(Res.string.filter_unlimited),
            style = MaterialTheme.typography.labelSmall,
            color =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}

@Composable
private fun StockFilterGrid(
    stocks: List<StockFilterOption>,
    selectedAssetId: String?,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        stocks.chunked(2).forEach { rowStocks ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowStocks.forEach { stock ->
                    StockFilterCard(
                        stock = stock,
                        selected = selectedAssetId == stock.assetId,
                        onClick = { onSelect(stock.assetId) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowStocks.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StockFilterCard(
    stock: StockFilterOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier =
            modifier
                .heightIn(min = 56.dp)
                .clip(shape)
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                ).border(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape,
                ).clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stock.name,
                style = MaterialTheme.typography.titleSmall,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stock.code,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (selected) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
