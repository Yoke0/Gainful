package com.yoke.gainful.feature.watchlist.overview

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalizedTime
import com.yoke.gainful.designsystem.components.ConfirmDialog
import com.yoke.gainful.designsystem.components.GainfulDialog
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.pageBottomPadding
import com.yoke.gainful.designsystem.components.rememberTextFieldStateWithCallback
import com.yoke.gainful.feature.watchlist.overview.components.ReorderableWatchlist
import com.yoke.gainful.feature.watchlist.overview.components.WatchlistEmptyState
import com.yoke.gainful.feature.watchlist.overview.components.WatchlistSearchBar
import com.yoke.gainful.feature.watchlist.overview.components.WatchlistSearchPanel
import com.yoke.gainful.feature.watchlist.overview.components.WatchlistToolbar
import com.yoke.gainful.timeago.rememberTimeAgoText
import com.yoke.gainful.ui.LocalTimeZone
import gainful.feature.watchlist.generated.resources.Res
import gainful.feature.watchlist.generated.resources.cancel
import gainful.feature.watchlist.generated.resources.confirm
import gainful.feature.watchlist.generated.resources.delete
import gainful.feature.watchlist.generated.resources.market_updated
import gainful.feature.watchlist.generated.resources.market_updated_unknown
import gainful.feature.watchlist.generated.resources.operation_failed
import gainful.feature.watchlist.generated.resources.remove_confirm_message
import gainful.feature.watchlist.generated.resources.remove_confirm_title
import gainful.feature.watchlist.generated.resources.watchlist_followed_ago
import gainful.feature.watchlist.generated.resources.watchlist_limit_reached_body
import gainful.feature.watchlist.generated.resources.watchlist_limit_reached_title
import gainful.feature.watchlist.generated.resources.watchlist_over_limit
import gainful.feature.watchlist.generated.resources.watchlist_title
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds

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
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val imeVisible by remember(imeInsets, density) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }
    val searchState =
        rememberTextFieldStateWithCallback(
            initialText = uiState.query,
            onTextChanged = { onIntent(WatchlistIntent.QueryChanged(it)) },
        )

    var highlightedQuoteId by remember { mutableStateOf<String?>(null) }
    var pendingScrollToBottom by remember { mutableStateOf(false) }
    var pendingRemovalQuoteId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<WatchlistEvent.Error?>(null) }
    var limitReachedLimit by remember { mutableStateOf<Int?>(null) }
    val currentUiState by rememberUpdatedState(uiState)
    val currentOnIntent by rememberUpdatedState(onIntent)

    LaunchedEffect(highlightedQuoteId) {
        if (highlightedQuoteId != null) {
            delay(HIGHLIGHT_DURATION_MS.milliseconds)
            highlightedQuoteId = null
        }
    }

    LaunchedEffect(uiState.items.size) {
        if (pendingScrollToBottom) {
            pendingScrollToBottom = false
            scrollState.scrollToBottomWithRetry()
        }
    }

    LaunchedEffect(events, focusManager, searchState) {
        events.collectLatest { event ->
            when (event) {
                is WatchlistEvent.Added -> {
                    // A successful add is a programmatic edit, not a ViewModel value echo.
                    searchState.clearText()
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

                is WatchlistEvent.LimitReached -> {
                    error = null
                    limitReachedLimit = event.limit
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(Res.string.remove_confirm_message, itemToRemove.name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (itemToRemove.followedAt > 0L) {
                        Text(
                            text =
                                stringResource(
                                    Res.string.watchlist_followed_ago,
                                    rememberTimeAgoText(itemToRemove.followedAt),
                                ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
        )
    }

    error?.let { failure ->
        GainfulDialog(
            title = stringResource(Res.string.operation_failed),
            onDismiss = { error = null },
            content = {
                failure.message?.takeIf { it.isNotBlank() }?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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

    limitReachedLimit?.let { limit ->
        GainfulDialog(
            onDismiss = { limitReachedLimit = null },
            title = stringResource(Res.string.watchlist_limit_reached_title),
            content = {
                Text(
                    text = stringResource(Res.string.watchlist_limit_reached_body, limit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            buttons = {
                PrimaryButton(
                    label = stringResource(Res.string.confirm),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { limitReachedLimit = null },
                )
            },
        )
    }

    GainfulScaffold(
        contentMaxWidth = PageContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(title = stringResource(Res.string.watchlist_title))
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            WatchlistSearchBar(
                state = searchState,
                focusRequester = focusRequester,
            )

            if (uiState.overLimitCount > 0) {
                Text(
                    text = stringResource(Res.string.watchlist_over_limit, uiState.overLimitCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }

            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            // Reserve the floating bottom bar so the fixed card and footnote stay above it.
                            .pageBottomPadding(),
                ) {
                    // Pinned below the search bar: only the list itself scrolls.
                    if (uiState.items.isNotEmpty()) {
                        WatchlistToolbar(
                            count = uiState.items.size,
                            editMode = uiState.editMode,
                            onToggleEdit = { onIntent(WatchlistIntent.ToggleEdit) },
                        )
                    }

                    Box(
                        modifier =
                            Modifier
                                // Shrink to the rows so a short list does not leave a large empty card.
                                .weight(1f, fill = false)
                                .fillMaxWidth(),
                    ) {
                        when {
                            uiState.isLoading && uiState.items.isEmpty() -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LoadingDots()
                                }
                            }

                            uiState.items.isEmpty() -> {
                                Column(
                                    modifier =
                                        Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState()),
                                ) {
                                    WatchlistEmptyState(onSearch = { focusRequester.requestFocus() })
                                }
                            }

                            else -> {
                                ReorderableWatchlist(
                                    items = uiState.items,
                                    editMode = uiState.editMode,
                                    highlightedQuoteId = highlightedQuoteId,
                                    scrollState = scrollState,
                                    onRemove = { pendingRemovalQuoteId = it },
                                    onCommitOrder = { onIntent(WatchlistIntent.CommitOrder(it)) },
                                    onItemClick = { item -> onStockClick(item.code, item.name, item.pinYin) },
                                )
                            }
                        }
                    }

                    if (uiState.items.isNotEmpty()) {
                        WatchlistFootnote(lastUpdated = uiState.lastUpdated)
                    }
                }

                if (uiState.isSearchPanelVisible) {
                    // Bound the overlay to the viewport above the keyboard (or the floating bar) so
                    // the full result list can scroll instead of being clipped by the screen edge.
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .imePadding()
                                .pageBottomPadding(bottomBarVisible = !imeVisible),
                    ) {
                        WatchlistSearchPanel(
                            query = uiState.query,
                            results = uiState.searchResults,
                            quotes = uiState.searchQuotes,
                            followedQuoteIds = uiState.followedQuoteIds,
                            atLimit = uiState.isAtLimit,
                            isSearching = uiState.isSearching,
                            onResultClick = { asset -> onIntent(WatchlistIntent.AddResult(asset)) },
                            modifier =
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchlistFootnote(lastUpdated: Long?) {
    val timeZone = LocalTimeZone.current
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text =
                if (lastUpdated != null && lastUpdated > 0L) {
                    stringResource(Res.string.market_updated, lastUpdated.formatLocalizedTime(timeZone))
                } else {
                    stringResource(Res.string.market_updated_unknown)
                },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private const val HIGHLIGHT_DURATION_MS = 900L

/** Pins the scroll to the bottom, retrying while the freshly added row settles in the layout. */
private suspend fun ScrollState.scrollToBottomWithRetry() {
    var target = maxValue
    repeat(3) {
        animateScrollTo(target)
        delay(60.milliseconds)
        val latest = maxValue
        if (latest <= target) return
        target = latest
    }
}
