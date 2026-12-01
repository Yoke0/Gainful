package com.yoke.gainful.feature.watchlist.overview

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalizedTime
import com.yoke.gainful.designsystem.components.ConfirmDialog
import com.yoke.gainful.designsystem.components.GainfulDialog
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.bottomBarPadding
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.feature.watchlist.overview.components.ReorderableWatchlist
import com.yoke.gainful.feature.watchlist.overview.components.WatchlistEmptyState
import com.yoke.gainful.feature.watchlist.overview.components.WatchlistFilteredEmptyState
import com.yoke.gainful.feature.watchlist.overview.components.WatchlistSearchBar
import com.yoke.gainful.feature.watchlist.overview.components.WatchlistSearchPanel
import com.yoke.gainful.feature.watchlist.overview.components.WatchlistToolbar
import gainful.feature.watchlist.generated.resources.Res
import gainful.feature.watchlist.generated.resources.cancel
import gainful.feature.watchlist.generated.resources.confirm
import gainful.feature.watchlist.generated.resources.delete
import gainful.feature.watchlist.generated.resources.market_updated
import gainful.feature.watchlist.generated.resources.market_updated_unknown
import gainful.feature.watchlist.generated.resources.operation_failed
import gainful.feature.watchlist.generated.resources.remove_confirm_message
import gainful.feature.watchlist.generated.resources.remove_confirm_title
import gainful.feature.watchlist.generated.resources.watchlist_title
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun WatchlistScreen(
    viewModel: WatchlistViewModel,
    onStockClick: (String, String, String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    WatchlistScreen(
        uiState = uiState,
        events = viewModel.events,
        onIntent = viewModel::onIntent,
        onStockClick = onStockClick,
    )
}

@Composable
private fun WatchlistScreen(
    uiState: WatchlistUiState,
    events: Flow<WatchlistEvent>,
    onIntent: (WatchlistIntent) -> Unit,
    onStockClick: (String, String, String) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }

    var highlightedQuoteId by remember { mutableStateOf<String?>(null) }
    var pendingScrollToBottom by remember { mutableStateOf(false) }
    var pendingRemovalQuoteId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<WatchlistEvent.Error?>(null) }
    val currentUiState by rememberUpdatedState(uiState)
    val currentOnIntent by rememberUpdatedState(onIntent)
    var viewportTopPx by remember { mutableFloatStateOf(0f) }
    var viewportBottomPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(highlightedQuoteId) {
        if (highlightedQuoteId != null) {
            delay(HIGHLIGHT_DURATION_MS)
            highlightedQuoteId = null
        }
    }

    LaunchedEffect(uiState.items.size) {
        if (pendingScrollToBottom) {
            pendingScrollToBottom = false
            scrollState.scrollToBottomWithRetry()
        }
    }

    LaunchedEffect(events, focusManager) {
        events.collectLatest { event ->
            when (event) {
                is WatchlistEvent.Added -> {
                    error = null
                    focusManager.clearFocus()
                    highlightedQuoteId = event.quoteId
                    if (currentUiState.items.any { it.quoteId == event.quoteId }) {
                        launch { scrollState.scrollToBottomWithRetry() }
                    } else {
                        pendingScrollToBottom = true
                    }
                }

                is WatchlistEvent.Error -> {
                    pendingRemovalQuoteId = null
                    error = event
                }
            }
        }
    }

    val itemToRemove = uiState.items.firstOrNull { it.quoteId == pendingRemovalQuoteId }
    LaunchedEffect(pendingRemovalQuoteId, itemToRemove?.quoteId, uiState.editMode) {
        if (itemToRemove == null || !uiState.editMode) pendingRemovalQuoteId = null
    }
    if (itemToRemove != null && uiState.editMode) {
        ConfirmDialog(
            title = stringResource(Res.string.remove_confirm_title),
            confirmText = stringResource(Res.string.delete),
            dismissText = stringResource(Res.string.cancel),
            onConfirm = {
                pendingRemovalQuoteId = null
                currentOnIntent(WatchlistIntent.RemoveItem(itemToRemove.quoteId))
            },
            onDismiss = { pendingRemovalQuoteId = null },
            content = {
                Text(
                    text = stringResource(Res.string.remove_confirm_message, itemToRemove.name),
                    fontSize = 14.sp,
                    color = TextSecondary,
                )
            },
        )
    }

    error?.let { failure ->
        GainfulDialog(
            title = stringResource(Res.string.operation_failed),
            onDismiss = { error = null },
            content = {
                failure.message?.takeIf { it.isNotBlank() }?.let { message ->
                    Text(text = message, fontSize = 14.sp, color = TextSecondary)
                }
            },
            buttons = {
                PrimaryButton(
                    label = stringResource(Res.string.confirm),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { error = null },
                )
            },
        )
    }

    GainfulScaffold(
        appTopBar = {
            GainfulTopAppBar(title = stringResource(Res.string.watchlist_title))
        },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            WatchlistSearchBar(
                query = uiState.query,
                focusRequester = focusRequester,
                onQueryChanged = { onIntent(WatchlistIntent.QueryChanged(it)) },
                onClear = { onIntent(WatchlistIntent.ClearQuery) },
            )

            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Pinned below the search bar: only the list itself scrolls.
                    if (uiState.items.isNotEmpty()) {
                        WatchlistToolbar(
                            count = uiState.visibleCount,
                            showHoldings = uiState.showHoldings,
                            editMode = uiState.editMode,
                            canEdit = uiState.canEdit,
                            onToggleShowHoldings = { onIntent(WatchlistIntent.ToggleShowHoldings) },
                            onToggleEdit = { onIntent(WatchlistIntent.ToggleEdit) },
                        )
                    }

                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                // Keep the card's rounded top edge while the list scrolls under it.
                                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                .onGloballyPositioned {
                                    val bounds = it.boundsInWindow()
                                    viewportTopPx = bounds.top
                                    viewportBottomPx = bounds.bottom
                                }
                                .verticalScroll(scrollState),
                    ) {
                        if (uiState.isLoading && uiState.items.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(top = 80.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                LoadingDots()
                            }
                        } else {
                            if (uiState.items.isEmpty()) {
                                WatchlistEmptyState(onSearch = { focusRequester.requestFocus() })
                            } else {
                                if (uiState.visibleItems.isNotEmpty()) {
                                    WatchlistCard(
                                        uiState = uiState,
                                        highlightedQuoteId = highlightedQuoteId,
                                        scrollState = scrollState,
                                        viewportTopPx = viewportTopPx,
                                        viewportBottomPx = viewportBottomPx,
                                        onIntent = onIntent,
                                        onRequestRemove = { pendingRemovalQuoteId = it },
                                        onStockClick = onStockClick,
                                    )
                                }

                                if (uiState.isFilteredEmpty) {
                                    WatchlistFilteredEmptyState(
                                        onShowHoldings = { onIntent(WatchlistIntent.ShowHoldings) },
                                    )
                                }
                            }

                            WatchlistFootnote(lastUpdated = uiState.lastUpdated)
                        }

                        Spacer(modifier = Modifier.bottomBarPadding())
                    }
                }

                if (uiState.isSearchPanelVisible) {
                    WatchlistSearchPanel(
                        results = uiState.searchResults,
                        quotes = uiState.searchQuotes,
                        followedQuoteIds = uiState.followedQuoteIds,
                        isSearching = uiState.isSearching,
                        onResultClick = { asset -> onIntent(WatchlistIntent.AddResult(asset)) },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchlistCard(
    uiState: WatchlistUiState,
    highlightedQuoteId: String?,
    scrollState: ScrollState,
    viewportTopPx: Float,
    viewportBottomPx: Float,
    onIntent: (WatchlistIntent) -> Unit,
    onRequestRemove: (String) -> Unit,
    onStockClick: (String, String, String) -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Card)
                .border(1.dp, Color.White.copy(alpha = 0.04f), shape),
    ) {
        ReorderableWatchlist(
            items = uiState.visibleItems,
            editMode = uiState.editMode,
            highlightedQuoteId = highlightedQuoteId,
            scrollState = scrollState,
            viewportTopPx = viewportTopPx,
            viewportBottomPx = viewportBottomPx,
            onRemove = onRequestRemove,
            onCommitOrder = { onIntent(WatchlistIntent.CommitOrder(it)) },
            onItemClick = { item -> onStockClick(item.code, item.name, item.pinYin) },
        )
    }
}

@Composable
private fun WatchlistFootnote(lastUpdated: Long?) {
    Text(
        text =
            if (lastUpdated != null && lastUpdated > 0L) {
                stringResource(Res.string.market_updated, lastUpdated.formatLocalizedTime())
            } else {
                stringResource(Res.string.market_updated_unknown)
            },
        fontSize = 10.sp,
        color = TextMuted,
        textAlign = TextAlign.Center,
        letterSpacing = 0.3.sp,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    )
}

private const val HIGHLIGHT_DURATION_MS = 900L

/** Pins the scroll to the bottom, retrying while the freshly added row settles in the layout. */
private suspend fun ScrollState.scrollToBottomWithRetry() {
    var target = maxValue
    repeat(3) {
        animateScrollTo(target)
        delay(60)
        val latest = maxValue
        if (latest <= target) return
        target = latest
    }
}
