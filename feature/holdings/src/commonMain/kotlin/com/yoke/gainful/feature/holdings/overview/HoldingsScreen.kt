package com.yoke.gainful.feature.holdings.overview

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatLocalizedDate
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTooltipPlacement
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LocalSharedTransitionScope
import com.yoke.gainful.designsystem.components.NavIconButton
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.pageBottomPadding
import com.yoke.gainful.feature.holdings.overview.components.AllocationCard
import com.yoke.gainful.feature.holdings.overview.components.AllocationItem
import com.yoke.gainful.feature.holdings.overview.components.AllocationPanelBounds
import com.yoke.gainful.feature.holdings.overview.components.ClosedListHeader
import com.yoke.gainful.feature.holdings.overview.components.DetailCell
import com.yoke.gainful.feature.holdings.overview.components.HoldingDetailSheet
import com.yoke.gainful.feature.holdings.overview.components.HoldingSheetData
import com.yoke.gainful.feature.holdings.overview.components.HoldingsListCard
import com.yoke.gainful.feature.holdings.overview.components.HoldingsListHeader
import com.yoke.gainful.feature.holdings.overview.components.HoldingsSummaryCard
import com.yoke.gainful.feature.holdings.overview.components.buildAllocationItems
import com.yoke.gainful.model.ClosedPosition
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.LocalTimeZone
import com.yoke.gainful.ui.ObserveSnackbarEvents
import com.yoke.gainful.ui.SnackbarTone
import com.yoke.gainful.ui.StockRowData
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import com.yoke.gainful.ui.showGainfulSnackbar
import gainful.core.designsystem.generated.resources.ic_refresh
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.closed_amount
import gainful.feature.holdings.generated.resources.closed_date
import gainful.feature.holdings.generated.resources.closed_quantity
import gainful.feature.holdings.generated.resources.detail_closed_kicker
import gainful.feature.holdings.generated.resources.detail_holding_kicker
import gainful.feature.holdings.generated.resources.holding_cost_value
import gainful.feature.holdings.generated.resources.holding_market_value
import gainful.feature.holdings.generated.resources.holding_pnl
import gainful.feature.holdings.generated.resources.holding_quantity
import gainful.feature.holdings.generated.resources.holding_quantity_label
import gainful.feature.holdings.generated.resources.holdings_title
import gainful.feature.holdings.generated.resources.liquidation_price
import gainful.feature.holdings.generated.resources.load_failed
import gainful.feature.holdings.generated.resources.profit_loss_rate
import gainful.feature.holdings.generated.resources.quotes_refresh_failed
import gainful.feature.holdings.generated.resources.quotes_refreshed
import gainful.feature.holdings.generated.resources.realized_pnl
import gainful.feature.holdings.generated.resources.refresh_in_progress
import gainful.feature.holdings.generated.resources.refresh_quotes
import gainful.feature.holdings.generated.resources.refresh_unavailable
import gainful.feature.holdings.generated.resources.return_rate
import gainful.feature.holdings.generated.resources.today_pnl
import gainful.feature.holdings.generated.resources.trade_note_closed
import gainful.feature.holdings.generated.resources.trade_note_holding
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun HoldingsScreen(
    viewModel: HoldingsViewModel,
    onStockClick: (String, String, String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = LocalSnackbarHostState.current

    val loadFailedMessage = stringResource(Res.string.load_failed)
    val refreshedMessage = stringResource(Res.string.quotes_refreshed)
    val refreshFailedMessage = stringResource(Res.string.quotes_refresh_failed)

    ObserveSnackbarEvents(
        events = viewModel.events,
        snackbarHostState = snackbarHostState,
        fallbackMessage = loadFailedMessage,
    )

    LaunchedEffect(viewModel.refreshEvents) {
        viewModel.refreshEvents.collect { event ->
            val refreshed = event is HoldingsEvent.Refreshed
            snackbarHostState.showGainfulSnackbar(
                message = if (refreshed) refreshedMessage else refreshFailedMessage,
                tone = if (refreshed) SnackbarTone.Success else SnackbarTone.Error,
            )
        }
    }

    HoldingsScreen(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onStockClick = onStockClick,
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun HoldingsScreen(
    uiState: HoldingsUiState,
    onIntent: (HoldingsIntent) -> Unit,
    onStockClick: (String, String, String) -> Unit,
) {
    val liveItems =
        remember(uiState.holdings, uiState.totalValue) {
            buildAllocationItems(uiState.holdings, uiState.totalValue)
        }
    val overlayState = LocalAllocationOverlayState.current

    HoldingsContent(
        uiState = uiState,
        allocationItems = overlayState?.items ?: liveItems,
        allocationOpen = overlayState?.visibility?.targetState ?: uiState.isAllocationOpen,
        allocationOverlayMounted = overlayState?.mounted ?: uiState.isAllocationOpen,
        onAllocationPanelBoundsChanged = { bounds ->
            overlayState?.panelBounds?.value = bounds
        },
        onIntent = onIntent,
        sharedTransitionScope = LocalSharedTransitionScope.current,
    )
    val selection = uiState.selectedDetail
    val selectedHolding =
        (selection as? SelectedDetail.Holding)?.let { selected ->
            uiState.holdings.firstOrNull { it.assetId == selected.assetId }
        }
    val selectedClosed =
        (selection as? SelectedDetail.Closed)?.let { selected ->
            uiState.closedPositions.firstOrNull { it.assetId == selected.assetId }
        }

    LaunchedEffect(selection, selectedHolding, selectedClosed) {
        if (selection != null && selectedHolding == null && selectedClosed == null) {
            onIntent(HoldingsIntent.DismissDetail)
        }
    }

    if (selectedHolding != null) {
        key(selectedHolding.assetId) {
            HoldingDetailSheet(
                data = selectedHolding.toSheetData(),
                transactions = uiState.detailTransactions,
                onDismiss = { onIntent(HoldingsIntent.DismissDetail) },
                onViewStock = {
                    onIntent(HoldingsIntent.DismissDetail)
                    onStockClick(selectedHolding.code, selectedHolding.name, selectedHolding.pinYin)
                },
            )
        }
    }

    if (selectedClosed != null) {
        key(selectedClosed.assetId) {
            HoldingDetailSheet(
                data = selectedClosed.toSheetData(),
                transactions = uiState.detailTransactions,
                onDismiss = { onIntent(HoldingsIntent.DismissDetail) },
                onViewStock = {
                    onIntent(HoldingsIntent.DismissDetail)
                    onStockClick(selectedClosed.code, selectedClosed.name, selectedClosed.pinYin)
                },
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun HoldingsContent(
    uiState: HoldingsUiState,
    allocationItems: List<AllocationItem>,
    allocationOpen: Boolean,
    allocationOverlayMounted: Boolean,
    onAllocationPanelBoundsChanged: (AllocationPanelBounds) -> Unit,
    onIntent: (HoldingsIntent) -> Unit,
    sharedTransitionScope: SharedTransitionScope?,
) {
    var frozenAllocationHeightPx by remember { mutableIntStateOf(0) }
    // Plain holder: the measured card height is only needed when the overlay opens, so it must
    // not feed back into composition on every layout pass.
    val measuredAllocationHeightPx = remember { intArrayOf(0) }
    // Plain holder: only left/width matter, and they change on window/sidebar resize, not on
    // scroll, so they must not write snapshot state on every layout pass.
    val measuredAllocationBounds = remember { arrayOfNulls<AllocationPanelBounds>(1) }
    val density = LocalDensity.current
    val frozenAllocationHeight = with(density) { frozenAllocationHeightPx.toDp() }
    val holdingRows = remember(uiState.holdings) { uiState.holdings.map { it.toStockRowData() } }
    val closedRows = remember(uiState.closedPositions) { uiState.closedPositions.map { it.toStockRowData() } }

    GainfulScaffold(
        modifier =
            Modifier
                .padding(horizontal = 16.dp)
                .then(
                    if (allocationOverlayMounted) {
                        Modifier.semantics { hideFromAccessibility() }
                    } else {
                        Modifier
                    },
                ),
        contentMaxWidth = PageContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(Res.string.holdings_title),
                actions = {
                    RefreshAction(
                        isRefreshing = uiState.isRefreshing,
                        enabled = uiState.holdings.isNotEmpty() || uiState.closedPositions.isNotEmpty(),
                        onClick = { onIntent(HoldingsIntent.Refresh) },
                    )
                },
            )
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
            ) {
                Spacer(modifier = Modifier.height(4.dp))

                HoldingsSummaryCard(
                    totalValue = uiState.totalValue,
                    totalDayPnl = uiState.totalDayPnl,
                    totalDayPnlPct = uiState.totalDayPnlPct,
                    holdingPnl = uiState.holdingPnl,
                    holdingPnlPct = uiState.holdingPnlPct,
                )

                if (allocationItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .then(
                                    if (allocationOpen && frozenAllocationHeightPx > 0) {
                                        Modifier.height(frozenAllocationHeight)
                                    } else {
                                        Modifier
                                    },
                                )
                                .onGloballyPositioned { coordinates ->
                                    val bounds = coordinates.boundsInRoot()
                                    val left = bounds.left.roundToInt()
                                    val width = bounds.width.roundToInt()
                                    val previous = measuredAllocationBounds[0]
                                    if (
                                        previous == null ||
                                        previous.leftPx != left ||
                                        previous.widthPx != width
                                    ) {
                                        val updated =
                                            AllocationPanelBounds(leftPx = left, widthPx = width)
                                        measuredAllocationBounds[0] = updated
                                        onAllocationPanelBoundsChanged(updated)
                                    }
                                },
                    ) {
                        AllocationCard(
                            items = allocationItems,
                            allocationOpen = allocationOpen,
                            onOpenAllocation = {
                                // Freeze the height before the overlay mounts so the list keeps its
                                // scroll position without a layout-to-composition write loop.
                                frozenAllocationHeightPx = measuredAllocationHeightPx[0]
                                onIntent(HoldingsIntent.OpenAllocation)
                            },
                            modifier = Modifier.onSizeChanged { measuredAllocationHeightPx[0] = it.height },
                            sharedTransitionScope = sharedTransitionScope,
                        )
                    }
                }

                if (uiState.holdings.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HoldingsListHeader(
                        count = uiState.holdings.size,
                        sort = uiState.sort,
                        onSortSelected = { onIntent(HoldingsIntent.SetSort(it)) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    HoldingsListCard(
                        rows = holdingRows,
                        onRowClick = { row -> onIntent(HoldingsIntent.OpenHoldingDetail(row.id)) },
                    )
                }

                if (uiState.closedPositions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    ClosedListHeader(count = uiState.closedPositions.size)
                    Spacer(modifier = Modifier.height(8.dp))
                    HoldingsListCard(
                        rows = closedRows,
                        onRowClick = { row -> onIntent(HoldingsIntent.OpenClosedDetail(row.id)) },
                    )
                }

                // Keep the last section clear of the floating bar.
                Spacer(modifier = Modifier.pageBottomPadding())
            }
        }
    }
}

@Composable
private fun RefreshAction(
    isRefreshing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "refresh")
    val rotation by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 650),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "refreshRotation",
        )

    NavIconButton(
        icon = painterResource(DsRes.drawable.ic_refresh),
        contentDescription = stringResource(Res.string.refresh_quotes),
        tooltip =
            when {
                isRefreshing -> stringResource(Res.string.refresh_in_progress)
                !enabled -> stringResource(Res.string.refresh_unavailable)
                else -> stringResource(Res.string.refresh_quotes)
            },
        tooltipPlacement = GainfulTooltipPlacement.Below,
        containerColor =
            if (isRefreshing) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        contentColor =
            if (isRefreshing) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        borderColor =
            if (isRefreshing) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        modifier =
            Modifier.graphicsLayer {
                rotationZ = if (isRefreshing) rotation else 0f
                alpha = if (enabled) 1f else 0.5f
            },
        onClick = {
            if (enabled && !isRefreshing) onClick()
        },
    )
}

@Composable
private fun HoldingDisplay.toSheetData(): HoldingSheetData {
    val hasQuote = this.hasQuote
    val pnlColor = if (totalGain >= 0) gainColor else lossColor
    val dayColor = if (dayPnl >= 0) gainColor else lossColor

    return HoldingSheetData(
        kicker = stringResource(Res.string.detail_holding_kicker),
        name = name,
        code = code,
        price = currentPrice,
        changeAmount = changeAmount,
        changePercent = changePercent,
        hasQuote = hasQuote,
        cells =
            listOf(
                DetailCell(
                    label = stringResource(Res.string.holding_market_value),
                    value = if (hasQuote) totalMarketValue.formatLocalized() else "--",
                ),
                DetailCell(
                    label = stringResource(Res.string.holding_cost_value),
                    value = totalCost.formatLocalized(),
                ),
                DetailCell(
                    label = stringResource(Res.string.holding_quantity_label),
                    value = stringResource(Res.string.holding_quantity, quantity.toInt()),
                ),
                DetailCell(
                    label = stringResource(Res.string.holding_pnl),
                    value = if (hasQuote) totalGain.formatSigned() else "--",
                    color = pnlColor,
                ),
                DetailCell(
                    label = stringResource(Res.string.profit_loss_rate),
                    value = if (hasQuote) "${totalGainPercent.formatSigned()}%" else "--",
                    color = pnlColor,
                ),
                DetailCell(
                    label = stringResource(Res.string.today_pnl),
                    value = if (hasQuote) dayPnl.formatSigned() else "--",
                    color = dayColor,
                ),
            ),
        note = stringResource(Res.string.trade_note_holding),
    )
}

@Composable
private fun ClosedPosition.toSheetData(): HoldingSheetData {
    val timeZone = LocalTimeZone.current
    val pnlColor = if (realizedGain >= 0) gainColor else lossColor

    return HoldingSheetData(
        kicker = stringResource(Res.string.detail_closed_kicker),
        name = name,
        code = code,
        price = currentPrice,
        changeAmount = changeAmount,
        changePercent = changePercent,
        hasQuote = hasQuote,
        cells =
            listOf(
                DetailCell(
                    label = stringResource(Res.string.liquidation_price),
                    value = lastSellPrice.formatLocalized(),
                ),
                DetailCell(
                    label = stringResource(Res.string.closed_quantity),
                    value = stringResource(Res.string.holding_quantity, quantity.toInt()),
                ),
                DetailCell(
                    label = stringResource(Res.string.closed_date),
                    value = lastSellDate.formatLocalizedDate(timeZone),
                ),
                DetailCell(
                    label = stringResource(Res.string.closed_amount),
                    value = totalSells.formatLocalized(),
                ),
                DetailCell(
                    label = stringResource(Res.string.realized_pnl),
                    value = realizedGain.formatSigned(),
                    color = pnlColor,
                ),
                DetailCell(
                    label = stringResource(Res.string.return_rate),
                    value = "${realizedGainPercent.formatSigned()}%",
                    color = pnlColor,
                ),
            ),
        note = stringResource(Res.string.trade_note_closed),
    )
}

private fun HoldingDisplay.toStockRowData(): StockRowData =
    StockRowData(
        id = assetId,
        name = name,
        code = code,
        price = currentPrice,
        changeAmount = changeAmount,
        changePercent = changePercent,
        preClose = preClose,
        trends = trends,
        hasQuote = hasQuote,
    )

private fun ClosedPosition.toStockRowData(): StockRowData =
    StockRowData(
        id = assetId,
        name = name,
        code = code,
        price = currentPrice,
        changeAmount = changeAmount,
        changePercent = changePercent,
        preClose = preClose,
        trends = trends,
        hasQuote = hasQuote,
    )
