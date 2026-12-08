package com.yoke.gainful.feature.transactions.overview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.NavIconButton
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.bottomBarPadding
import com.yoke.gainful.designsystem.components.rememberTextFieldStateWithCallback
import com.yoke.gainful.designsystem.theme.Background
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDim
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.Surface2
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.feature.transactions.overview.components.TransactionsSearchBar
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.TransactionCard
import com.yoke.gainful.ui.TransactionDisplayItem
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.core.designsystem.generated.resources.ic_clipboard
import gainful.core.designsystem.generated.resources.ic_search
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
import gainful.core.ui.generated.resources.year_month_format
import gainful.feature.transactions.generated.resources.Res
import gainful.feature.transactions.generated.resources.add_button
import gainful.feature.transactions.generated.resources.add_first_trade
import gainful.feature.transactions.generated.resources.all
import gainful.feature.transactions.generated.resources.buy
import gainful.feature.transactions.generated.resources.clear
import gainful.feature.transactions.generated.resources.clear_filters
import gainful.feature.transactions.generated.resources.clear_search
import gainful.feature.transactions.generated.resources.delete_failed
import gainful.feature.transactions.generated.resources.delete_success
import gainful.feature.transactions.generated.resources.dividend
import gainful.feature.transactions.generated.resources.net_inflow
import gainful.feature.transactions.generated.resources.net_outflow
import gainful.feature.transactions.generated.resources.no_match_records_hint
import gainful.feature.transactions.generated.resources.no_match_records_title
import gainful.feature.transactions.generated.resources.no_trade_records_empty
import gainful.feature.transactions.generated.resources.no_trade_records_hint
import gainful.feature.transactions.generated.resources.search_open
import gainful.feature.transactions.generated.resources.search_result_line
import gainful.feature.transactions.generated.resources.sell
import gainful.feature.transactions.generated.resources.summary_all_trades
import gainful.feature.transactions.generated.resources.summary_buy_amount
import gainful.feature.transactions.generated.resources.summary_dividend_income
import gainful.feature.transactions.generated.resources.summary_fee_format
import gainful.feature.transactions.generated.resources.summary_sell_amount
import gainful.feature.transactions.generated.resources.trade_count_unit
import gainful.feature.transactions.generated.resources.transactions_title
import gainful.feature.transactions.generated.resources.view_all
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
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
            snackbarHostState.showSnackbar(
                when (event) {
                    TransactionsEvent.Deleted -> deletedMessage
                    is TransactionsEvent.DeleteFailed -> event.message ?: deleteFailedMessage
                },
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
    val searchState =
        rememberTextFieldStateWithCallback(
            initialText = uiState.searchQuery,
            onTextChanged = { onIntent(TransactionsIntent.SetSearchQuery(it)) },
        )
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.searchQuery) {
        if (searchState.text.toString() != uiState.searchQuery) {
            searchState.setTextAndPlaceCursorAtEnd(uiState.searchQuery)
        }
    }

    LaunchedEffect(uiState.isSearchOpen) {
        if (uiState.isSearchOpen) {
            delay(150)
            runCatching { focusRequester.requestFocus() }
        } else {
            focusManager.clearFocus()
        }
    }

    LaunchedEffect(uiState.filterType, uiState.searchQuery) {
        listState.scrollToItem(0)
    }

    val filtered =
        remember(uiState.transactions, uiState.filterType, uiState.searchQuery) {
            filterTransactions(uiState.transactions, uiState.filterType, uiState.searchQuery)
        }
    val summary = remember(uiState.transactions) { summarize(uiState.transactions) }
    val groups = remember(filtered) { groupByMonth(filtered, TimeZone.currentSystemDefault()) }
    val buyCount = remember(uiState.transactions) { uiState.transactions.count { it.type == TransactionType.BUY } }
    val sellCount = remember(uiState.transactions) { uiState.transactions.count { it.type == TransactionType.SELL } }
    val dividendCount =
        remember(uiState.transactions) { uiState.transactions.count { it.type == TransactionType.DIVIDEND } }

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

    val clearSearch = {
        searchState.clearText()
        onIntent(TransactionsIntent.SetSearchQuery(""))
    }

    GainfulScaffold(
        modifier = Modifier,
        appTopBar = {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                GainfulTopAppBar(
                    title = stringResource(Res.string.transactions_title),
                    actions = {
                        NavIconButton(
                            icon = painterResource(DsRes.drawable.ic_search),
                            contentDescription = stringResource(Res.string.search_open),
                            containerColor = if (uiState.isSearchOpen) GoldDim else Surface,
                            contentColor = if (uiState.isSearchOpen) Gold else TextSecondary,
                            borderColor = if (uiState.isSearchOpen) Gold.copy(alpha = 0.45f) else Border,
                            onClick = { onIntent(TransactionsIntent.SetSearchOpen(!uiState.isSearchOpen)) },
                        )
                        PrimaryButton(
                            label = stringResource(Res.string.add_button),
                            onClick = onAddTransaction,
                        )
                    },
                )

                AnimatedVisibility(
                    visible = uiState.isSearchOpen,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    Column(modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)) {
                        TransactionsSearchBar(
                            state = searchState,
                            focusRequester = focusRequester,
                            onClear = clearSearch,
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
            if (uiState.transactions.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = stringResource(Res.string.no_trade_records_empty),
                        hint = stringResource(Res.string.no_trade_records_hint),
                        actionLabel = stringResource(Res.string.add_first_trade),
                        onAction = onAddTransaction,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                    )
                }
            } else {
                item(key = "chips") {
                    FilterChipsRow(
                        filterType = uiState.filterType,
                        totalCount = uiState.transactions.size,
                        buyCount = buyCount,
                        sellCount = sellCount,
                        dividendCount = dividendCount,
                        onFilterSelected = { onIntent(TransactionsIntent.SetFilter(it)) },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                if (uiState.searchQuery.isBlank()) {
                    item(key = "summary") {
                        SummaryCard(
                            summary = summary,
                            count = uiState.transactions.size,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                } else {
                    item(key = "search-result") {
                        SearchResultLine(
                            query = uiState.searchQuery.trim(),
                            count = filtered.size,
                            onClear = clearSearch,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "no-match") {
                        EmptyState(
                            title = stringResource(Res.string.no_match_records_title),
                            hint = stringResource(Res.string.no_match_records_hint),
                            actionLabel =
                                when {
                                    uiState.searchQuery.isNotBlank() -> stringResource(Res.string.clear_search)
                                    uiState.filterType != null -> stringResource(Res.string.clear_filters)
                                    else -> stringResource(Res.string.view_all)
                                },
                            onAction = {
                                if (uiState.searchQuery.isNotBlank()) {
                                    clearSearch()
                                } else {
                                    onIntent(TransactionsIntent.SetFilter(null))
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                } else {
                    groups.forEach { group ->
                        stickyHeader(key = "month-${group.year}-${group.month}") {
                            MonthHeader(
                                label =
                                    stringResource(
                                        UiRes.string.year_month_format,
                                        group.year,
                                        monthNames[group.month - 1],
                                    ),
                                count = group.count,
                                showFlow = uiState.filterType == null && uiState.searchQuery.isBlank(),
                                netFlow = group.summary.netFlow,
                                isNetInflow = group.summary.isNetInflow,
                            )
                        }
                        items(items = group.items, key = { it.id }) { trade ->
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
                Spacer(modifier = Modifier.bottomBarPadding())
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
private fun FilterChipsRow(
    filterType: TransactionType?,
    totalCount: Int,
    buyCount: Int,
    sellCount: Int,
    dividendCount: Int,
    onFilterSelected: (TransactionType?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FilterChip(
            label = stringResource(Res.string.all),
            count = totalCount,
            isSelected = filterType == null,
            onClick = { onFilterSelected(null) },
        )
        FilterChip(
            label = stringResource(Res.string.buy),
            count = buyCount,
            isSelected = filterType == TransactionType.BUY,
            onClick = { onFilterSelected(TransactionType.BUY) },
        )
        FilterChip(
            label = stringResource(Res.string.sell),
            count = sellCount,
            isSelected = filterType == TransactionType.SELL,
            onClick = { onFilterSelected(TransactionType.SELL) },
        )
        FilterChip(
            label = stringResource(Res.string.dividend),
            count = dividendCount,
            isSelected = filterType == TransactionType.DIVIDEND,
            onClick = { onFilterSelected(TransactionType.DIVIDEND) },
        )
    }
}

@Composable
private fun FilterChip(
    label: String,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier =
            Modifier
                .heightIn(min = 30.dp)
                .clip(shape)
                .background(if (isSelected) GoldDim else Surface)
                .border(1.dp, if (isSelected) Gold.copy(alpha = 0.46f) else Border, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isSelected) Gold else TextSecondary,
        )
        Text(
            text = "$count",
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            color = if (isSelected) Gold.copy(alpha = 0.72f) else TextMuted,
        )
    }
}

@Composable
private fun SummaryCard(
    summary: TransactionSummary,
    count: Int,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(Gold.copy(alpha = 0.075f), Card.copy(alpha = 0.93f)),
                    ),
                ).border(1.dp, Border, shape)
                .padding(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(Res.string.summary_all_trades),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
            )
            Text(
                text = stringResource(Res.string.trade_count_unit, count),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = TextMuted,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val textMeasurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val valueStyle =
                TextStyle(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            val availableCellWidth = with(density) { ((maxWidth - 2.dp) / 3 - 18.dp).toPx() }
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
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        valueColor = Gold,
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
                        valueColor = Gold,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(9.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Border.copy(alpha = 0.64f)),
        )
        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.Start),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text =
                        stringResource(
                            if (summary.isNetInflow) Res.string.net_inflow else Res.string.net_outflow,
                        ),
                    fontSize = 10.sp,
                    color = TextMuted,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = abs(summary.netFlow).formatLocalized(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = TextPrimary,
                )
            }
            Text(
                text = stringResource(Res.string.summary_fee_format, summary.fee.formatLocalized()),
                fontSize = 10.sp,
                color = TextMuted,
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
    Column(modifier = modifier.padding(horizontal = 9.dp)) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = TextMuted,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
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
                .background(Border.copy(alpha = 0.64f)),
    )
}

@Composable
private fun SearchResultLine(
    query: String,
    count: Int,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.search_result_line, query, count),
            fontSize = 10.sp,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(Res.string.clear),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Gold,
            modifier = Modifier.clickable(onClick = onClear),
        )
    }
}

@Composable
private fun MonthHeader(
    label: String,
    count: Int,
    showFlow: Boolean,
    netFlow: Double,
    isNetInflow: Boolean,
) {
    val countLabel = stringResource(Res.string.trade_count_unit, count)
    val flowLabel =
        if (showFlow) {
            stringResource(if (isNetInflow) Res.string.net_inflow else Res.string.net_outflow)
        } else {
            null
        }
    val meta =
        buildAnnotatedString {
            withStyle(SpanStyle(color = TextMuted)) { append(countLabel) }
            if (flowLabel != null) {
                withStyle(SpanStyle(color = TextMuted)) { append(" · $flowLabel ") }
                withStyle(SpanStyle(color = TextSecondary)) { append(abs(netFlow).formatLocalized()) }
            }
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(Background),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val textMeasurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val labelStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            val metaStyle = TextStyle(fontSize = 10.sp, fontFamily = FontFamily.Monospace)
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
                    .background(Border.copy(alpha = 0.28f)),
        )
    }
}

@Composable
private fun MonthLabel(label: String) {
    Text(
        text = label,
        fontSize = 13.sp,
        fontWeight = FontWeight.ExtraBold,
        color = TextSecondary,
    )
}

@Composable
private fun MonthMeta(meta: AnnotatedString, modifier: Modifier = Modifier) {
    Text(
        text = meta,
        fontSize = 10.sp,
        fontFamily = FontFamily.Monospace,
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
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Card)
                .border(1.dp, Border, shape)
                .padding(horizontal = 18.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Surface2)
                    .border(1.dp, Border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_clipboard),
                contentDescription = null,
                modifier = Modifier.size(19.dp),
                tint = TextSecondary,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = hint,
            fontSize = 11.sp,
            color = TextMuted,
            textAlign = TextAlign.Center,
            lineHeight = 17.sp,
        )
        Spacer(modifier = Modifier.height(14.dp))
        val buttonShape = RoundedCornerShape(50)
        Box(
            modifier =
                Modifier
                    .heightIn(min = 32.dp)
                    .clip(buttonShape)
                    .background(GoldDim)
                    .border(1.dp, Gold.copy(alpha = 0.45f), buttonShape)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = actionLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Gold,
            )
        }
    }
}
