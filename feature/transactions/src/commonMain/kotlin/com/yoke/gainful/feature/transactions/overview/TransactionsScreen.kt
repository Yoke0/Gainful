package com.yoke.gainful.feature.transactions.overview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTooltipPlacement
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.NavIconButton
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.pageBottomPadding
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.feature.transactions.overview.components.TransactionsFilterSheet
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.LocalTimeZone
import com.yoke.gainful.ui.SnackbarTone
import com.yoke.gainful.ui.TransactionCard
import com.yoke.gainful.ui.TransactionDisplayItem
import com.yoke.gainful.ui.displayLabel
import com.yoke.gainful.ui.failureMessage
import com.yoke.gainful.ui.formatYearMonthText
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import com.yoke.gainful.ui.showGainfulSnackbar
import gainful.core.designsystem.generated.resources.ic_clipboard
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_filter
import gainful.core.ui.generated.resources.month_1
import gainful.core.ui.generated.resources.month_10
import gainful.core.ui.generated.resources.month_11
import gainful.core.ui.generated.resources.month_12
import gainful.core.ui.generated.resources.month_2
import gainful.core.ui.generated.resources.month_3
import gainful.core.ui.generated.resources.month_4
import gainful.core.ui.generated.resources.month_5
import gainful.core.ui.generated.resources.month_6
import gainful.core.ui.generated.resources.month_7
import gainful.core.ui.generated.resources.month_8
import gainful.core.ui.generated.resources.month_9
import gainful.feature.transactions.generated.resources.Res
import gainful.feature.transactions.generated.resources.add_button
import gainful.feature.transactions.generated.resources.add_first_trade
import gainful.feature.transactions.generated.resources.delete_failed
import gainful.feature.transactions.generated.resources.delete_success
import gainful.feature.transactions.generated.resources.filter_active_tooltip
import gainful.feature.transactions.generated.resources.filter_clear
import gainful.feature.transactions.generated.resources.filter_clear_all
import gainful.feature.transactions.generated.resources.filter_no_match_hint
import gainful.feature.transactions.generated.resources.filter_no_match_title
import gainful.feature.transactions.generated.resources.filter_open
import gainful.feature.transactions.generated.resources.filter_remove
import gainful.feature.transactions.generated.resources.filter_summary
import gainful.feature.transactions.generated.resources.net_inflow
import gainful.feature.transactions.generated.resources.net_outflow
import gainful.feature.transactions.generated.resources.no_trade_records_empty
import gainful.feature.transactions.generated.resources.no_trade_records_hint
import gainful.feature.transactions.generated.resources.summary_all_trades
import gainful.feature.transactions.generated.resources.summary_buy_amount
import gainful.feature.transactions.generated.resources.summary_dividend_income
import gainful.feature.transactions.generated.resources.summary_fee_format
import gainful.feature.transactions.generated.resources.summary_sell_amount
import gainful.feature.transactions.generated.resources.trade_count_unit
import gainful.feature.transactions.generated.resources.transactions_title
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.time.Clock
import gainful.core.designsystem.generated.resources.Res as DsRes
import gainful.core.ui.generated.resources.Res as UiRes

@Composable
fun TransactionsScreen(
    viewModel: TransactionsViewModel,
    onAddTransaction: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = LocalSnackbarHostState.current
    val deletedMessage = stringResource(Res.string.delete_success)
    val deleteFailedMessage = stringResource(Res.string.delete_failed)

    LaunchedEffect(viewModel, deletedMessage, deleteFailedMessage) {
        viewModel.events.collect { event ->
            snackbarHostState.showGainfulSnackbar(
                message =
                    when (event) {
                        TransactionsEvent.Deleted -> deletedMessage
                        is TransactionsEvent.DeleteFailed -> event.failure?.let { failureMessage(it) } ?: deleteFailedMessage
                    },
                tone = if (event is TransactionsEvent.Deleted) SnackbarTone.Success else SnackbarTone.Error,
            )
        }
    }

    TransactionsScreen(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onAddTransaction = onAddTransaction,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransactionsScreen(
    uiState: TransactionsUiState,
    onIntent: (TransactionsIntent) -> Unit,
    onAddTransaction: () -> Unit,
) {
    val timeZone = LocalTimeZone.current
    val today = Clock.System.now().toLocalDateTime(timeZone).date
    val listState = rememberLazyListState()
    var showFilterSheet by remember { mutableStateOf(false) }
    // Only a filter change should reset the list; re-entering the screen restores its position.
    var lastScrolledFilter by remember { mutableStateOf(uiState.filter) }

    LaunchedEffect(uiState.filter) {
        if (lastScrolledFilter != uiState.filter) {
            lastScrolledFilter = uiState.filter
            listState.scrollToItem(0)
        }
    }

    val filtered =
        remember(uiState.transactions, uiState.filter, today, timeZone) {
            filterTransactions(uiState.transactions, uiState.filter, today, timeZone)
        }
    val summary = remember(filtered) { summarize(filtered) }
    val groups = remember(filtered, timeZone) { groupByMonth(filtered, timeZone) }
    val isFiltered = uiState.filter.isActive
    val selectedStockLabel =
        remember(uiState.transactions, uiState.filter.assetId) {
            uiState.filter.assetId?.let { assetId ->
                uiState.transactions.firstOrNull { it.assetId == assetId }?.name ?: assetId
            }
        }

    val monthNames =
        listOf(
            stringResource(UiRes.string.month_1),
            stringResource(UiRes.string.month_2),
            stringResource(UiRes.string.month_3),
            stringResource(UiRes.string.month_4),
            stringResource(UiRes.string.month_5),
            stringResource(UiRes.string.month_6),
            stringResource(UiRes.string.month_7),
            stringResource(UiRes.string.month_8),
            stringResource(UiRes.string.month_9),
            stringResource(UiRes.string.month_10),
            stringResource(UiRes.string.month_11),
            stringResource(UiRes.string.month_12),
        )

    GainfulScaffold(
        modifier = Modifier,
        contentMaxWidth = PageContentMaxWidth,
        appTopBar = {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                GainfulTopAppBar(
                    title = stringResource(Res.string.transactions_title),
                    actions = {
                        FilterButton(
                            activeCount = uiState.filter.activeCount,
                            onClick = { showFilterSheet = true },
                        )
                        PrimaryButton(
                            label = stringResource(Res.string.add_button),
                            onClick = onAddTransaction,
                        )
                    },
                )

                AnimatedVisibility(
                    visible = isFiltered,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        ActiveFiltersRow(
                            filter = uiState.filter,
                            stockLabel = selectedStockLabel,
                            onRemoveType = {
                                onIntent(TransactionsIntent.SetFilter(uiState.filter.copy(type = null)))
                            },
                            onRemoveDate = {
                                onIntent(
                                    TransactionsIntent.SetFilter(
                                        uiState.filter.copy(
                                            datePreset = TransactionDatePreset.ALL,
                                            customStartDate = null,
                                            customEndDate = null,
                                        ),
                                    ),
                                )
                            },
                            onRemoveStock = {
                                onIntent(TransactionsIntent.SetFilter(uiState.filter.copy(assetId = null)))
                            },
                            onClear = {
                                onIntent(TransactionsIntent.SetFilter(TransactionFilter()))
                            },
                            modifier = Modifier.widthIn(max = PageContentMaxWidth).fillMaxWidth(),
                        )
                    }
                }
            }
        },
    ) {
        LazyColumn(
            state = listState,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                uiState.transactions.isEmpty() -> {
                    item(key = "empty") {
                        EmptyState(
                            title = stringResource(Res.string.no_trade_records_empty),
                            hint = stringResource(Res.string.no_trade_records_hint),
                            actionLabel = stringResource(Res.string.add_first_trade),
                            onAction = onAddTransaction,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                        )
                    }
                }

                filtered.isEmpty() -> {
                    item(key = "no-match") {
                        EmptyState(
                            title = stringResource(Res.string.filter_no_match_title),
                            hint = stringResource(Res.string.filter_no_match_hint),
                            actionLabel = stringResource(Res.string.filter_clear_all),
                            onAction = {
                                onIntent(TransactionsIntent.SetFilter(TransactionFilter()))
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                        )
                    }
                }

                else -> {
                    item(key = "summary") {
                        SummaryCard(
                            summary = summary,
                            count = filtered.size,
                            isFiltered = isFiltered,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    groups.forEach { group ->
                        stickyHeader(key = "month-${group.year}-${group.month}") {
                            MonthHeader(
                                label =
                                    formatYearMonthText(
                                        group.year,
                                        monthNames[group.month - 1],
                                    ),
                                count = group.count,
                                netFlow = group.summary.netFlow,
                                isNetInflow = group.summary.isNetInflow,
                            )
                        }
                        items(
                            items = group.items,
                            key = { it.id },
                            contentType = { "transaction" },
                        ) { trade ->
                            TransactionCard(
                                item = trade.toDisplayItem(),
                                onClick = { onIntent(TransactionsIntent.SelectTransaction(trade.id)) },
                                showYear = false,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }

            item(key = "bottom-space") {
                // The 8dp item spacing above this spacer completes the unified 16dp page tail.
                Spacer(modifier = Modifier.pageBottomPadding(tail = 8.dp))
            }
        }
    }

    uiState.selectedTransaction?.let { transaction ->
        key(transaction.id) {
            TransactionDetailSheet(
                item = transaction,
                onDismiss = { onIntent(TransactionsIntent.DismissTransactionDetail) },
                onDelete = { onIntent(TransactionsIntent.DeleteTransaction(it)) },
            )
        }
    }

    if (showFilterSheet) {
        TransactionsFilterSheet(
            initialFilter = uiState.filter,
            transactions = uiState.transactions,
            onApply = {
                onIntent(TransactionsIntent.SetFilter(it))
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
        )
    }
}

@Composable
private fun FilterButton(
    activeCount: Int,
    onClick: () -> Unit,
) {
    val isActive = activeCount > 0
    val tooltipText =
        if (isActive) {
            stringResource(Res.string.filter_active_tooltip, activeCount)
        } else {
            stringResource(Res.string.filter_open)
        }
    BadgedBox(
        badge = {
            if (isActive) {
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        text = activeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        },
    ) {
        NavIconButton(
            icon = painterResource(DsRes.drawable.ic_filter),
            contentDescription = stringResource(Res.string.filter_open),
            tooltip = tooltipText,
            tooltipPlacement = GainfulTooltipPlacement.Below,
            containerColor =
                if (isActive) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            contentColor =
                if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            borderColor =
                if (isActive) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
            onClick = onClick,
        )
    }
}

@Composable
private fun ActiveFiltersRow(
    filter: TransactionFilter,
    stockLabel: String?,
    onRemoveType: () -> Unit,
    onRemoveDate: () -> Unit,
    onRemoveStock: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        filter.type?.let { type ->
            RemovableFilterChip(
                label = type.displayLabel(),
                onRemove = onRemoveType,
            )
        }
        if (filter.isDateFilterActive) {
            RemovableFilterChip(
                label = filter.dateFilterLabel(),
                onRemove = onRemoveDate,
            )
        }
        filter.assetId?.let { assetId ->
            RemovableFilterChip(
                label = stockLabel ?: assetId,
                onRemove = onRemoveStock,
            )
        }
        Text(
            text = stringResource(Res.string.filter_clear),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier =
                Modifier
                    .gainfulClickable(shape = MaterialTheme.shapes.small, onClick = onClear)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun RemovableFilterChip(
    label: String,
    onRemove: () -> Unit,
) {
    val shape = CircleShape
    Row(
        modifier =
            Modifier
                .heightIn(min = 30.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f), shape)
                .padding(start = 10.dp, end = 2.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        Box(
            modifier =
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .gainfulClickable(shape = CircleShape, onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_close),
                contentDescription = stringResource(Res.string.filter_remove, label),
                modifier = Modifier.size(10.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun TransactionItem.toDisplayItem(): TransactionDisplayItem =
    TransactionDisplayItem(
        name = name,
        code = code,
        pinYin = pinYin,
        type = type,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = tradeDate,
    )

@Composable
private fun SummaryCard(
    summary: TransactionSummary,
    count: Int,
    isFiltered: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.large
    val flowColor = if (summary.isNetInflow) gainColor else lossColor
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        colors =
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.075f),
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.93f),
                            ),
                    ),
                ).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text =
                    stringResource(
                        if (isFiltered) Res.string.filter_summary else Res.string.summary_all_trades,
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.trade_count_unit, count),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val textMeasurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val valueStyle =
                MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace)
            val availableCellWidth = with(density) { ((maxWidth - 2.dp) / 3 - 16.dp).toPx() }
            val values = listOf(summary.buyAmount, summary.sellAmount, summary.dividendAmount)
            val useStackedLayout =
                values.any { amount ->
                    textMeasurer.measure(
                        text = AnnotatedString(amount.formatLocalized()),
                        style = valueStyle,
                        softWrap = false,
                    ).size.width > availableCellWidth
                }
            if (useStackedLayout) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SummaryCell(
                        label = stringResource(Res.string.summary_buy_amount),
                        value = summary.buyAmount.formatLocalized(),
                        valueColor = gainColor,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SummaryCell(
                        label = stringResource(Res.string.summary_sell_amount),
                        value = summary.sellAmount.formatLocalized(),
                        valueColor = lossColor,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SummaryCell(
                        label = stringResource(Res.string.summary_dividend_income),
                        value = summary.dividendAmount.formatLocalized(),
                        valueColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                ) {
                    SummaryCell(
                        label = stringResource(Res.string.summary_buy_amount),
                        value = summary.buyAmount.formatLocalized(),
                        valueColor = gainColor,
                        modifier = Modifier.weight(1f),
                    )
                    SummaryDivider()
                    SummaryCell(
                        label = stringResource(Res.string.summary_sell_amount),
                        value = summary.sellAmount.formatLocalized(),
                        valueColor = lossColor,
                        modifier = Modifier.weight(1f),
                    )
                    SummaryDivider()
                    SummaryCell(
                        label = stringResource(Res.string.summary_dividend_income),
                        value = summary.dividendAmount.formatLocalized(),
                        valueColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.Start),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text =
                        stringResource(
                            if (summary.isNetInflow) Res.string.net_inflow else Res.string.net_outflow,
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = flowColor,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = abs(summary.netFlow).formatLocalized(),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = flowColor,
                )
            }
            Text(
                text = stringResource(Res.string.summary_fee_format, summary.fee.formatLocalized()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SummaryCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontFamily = FontFamily.Monospace,
            color = valueColor,
        )
    }
}

@Composable
private fun SummaryDivider() {
    Box(
        modifier =
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun MonthHeader(
    label: String,
    count: Int,
    netFlow: Double,
    isNetInflow: Boolean,
) {
    val countLabel = stringResource(Res.string.trade_count_unit, count)
    val flowLabel = stringResource(if (isNetInflow) Res.string.net_inflow else Res.string.net_outflow)
    val flowColor = if (isNetInflow) gainColor else lossColor
    val meta =
        buildAnnotatedString {
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(countLabel) }
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(" · ") }
            withStyle(SpanStyle(color = flowColor)) { append(flowLabel) }
            append(" ")
            withStyle(SpanStyle(color = flowColor)) { append(abs(netFlow).formatLocalized()) }
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val textMeasurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val labelStyle = MaterialTheme.typography.titleSmall
            val metaStyle =
                MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
            val labelWidth =
                textMeasurer.measure(
                    text = AnnotatedString(label),
                    style = labelStyle,
                    softWrap = false,
                ).size.width
            val metaWidth =
                textMeasurer.measure(
                    text = meta,
                    style = metaStyle,
                    softWrap = false,
                ).size.width
            val minGap = with(density) { 12.dp.toPx() }
            if (labelWidth + metaWidth + minGap <= constraints.maxWidth) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MonthLabel(label = label)
                    MonthMeta(meta = meta)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MonthLabel(label = label)
                    MonthMeta(meta = meta, modifier = Modifier.align(Alignment.End))
                }
            }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

@Composable
private fun MonthLabel(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun MonthMeta(meta: AnnotatedString, modifier: Modifier = Modifier) {
    Text(
        text = meta,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
        modifier = modifier,
    )
}

@Composable
private fun EmptyState(
    title: String,
    hint: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.large
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_clipboard),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        PrimaryButton(
            label = actionLabel,
            onClick = onAction,
        )
    }
}
