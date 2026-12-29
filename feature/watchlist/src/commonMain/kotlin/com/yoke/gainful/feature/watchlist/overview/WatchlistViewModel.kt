package com.yoke.gainful.feature.watchlist.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.WatchlistRules
import com.yoke.gainful.api.rest.toFailure
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.domain.usecase.asset.SearchAssetsUseCase
import com.yoke.gainful.domain.usecase.watchlist.AddToWatchlistUseCase
import com.yoke.gainful.domain.usecase.watchlist.GetWatchlistEntryCountUseCase
import com.yoke.gainful.domain.usecase.watchlist.GetWatchlistUseCase
import com.yoke.gainful.domain.usecase.watchlist.RemoveFromWatchlistUseCase
import com.yoke.gainful.domain.usecase.watchlist.ReorderWatchlistUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.WatchlistAddResult
import com.yoke.gainful.model.WatchlistItem
import com.yoke.gainful.sync.StockPriceFetchService
import com.yoke.gainful.ui.EventChannel
import com.yoke.gainful.ui.SnackbarEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class WatchlistViewModel internal constructor(
    private val getWatchlist: () -> Flow<List<WatchlistItem>>,
    private val searchAssets: suspend (String) -> List<Asset>,
    private val addToWatchlist: suspend (Asset) -> WatchlistAddResult,
    private val removeFromWatchlist: suspend (String) -> Unit,
    private val reorderWatchlist: suspend (List<String>) -> Unit,
    private val getBatchQuotes: suspend (List<String>) -> List<StockQuote>,
    private val fetchQuotes: suspend () -> Unit,
    private val getRefreshMinutes: suspend () -> Int,
    private val getLocalEntryCount: () -> Flow<Int> = { flowOf(0) },
) : ViewModel() {
    constructor(
        getWatchlistUseCase: GetWatchlistUseCase,
        getWatchlistEntryCountUseCase: GetWatchlistEntryCountUseCase,
        searchAssetsUseCase: SearchAssetsUseCase,
        addToWatchlistUseCase: AddToWatchlistUseCase,
        removeFromWatchlistUseCase: RemoveFromWatchlistUseCase,
        reorderWatchlistUseCase: ReorderWatchlistUseCase,
        marketRepository: MarketRepository,
        stockPriceFetchService: StockPriceFetchService,
        appSettingsRepository: AppSettingsRepository,
    ) : this(
        getWatchlist = { getWatchlistUseCase() },
        searchAssets = { searchAssetsUseCase(it) },
        addToWatchlist = { addToWatchlistUseCase(it) },
        removeFromWatchlist = { removeFromWatchlistUseCase(it) },
        reorderWatchlist = { reorderWatchlistUseCase(it) },
        getBatchQuotes = { marketRepository.getBatchQuotes(it) },
        fetchQuotes = { stockPriceFetchService.fetchAllHoldings() },
        getRefreshMinutes = { appSettingsRepository.appSettings.first().refreshMinutes },
        getLocalEntryCount = { getWatchlistEntryCountUseCase() },
    )

    private val _uiState = MutableStateFlow(WatchlistUiState())
    val uiState: StateFlow<WatchlistUiState> = _uiState.asStateFlow()

    private val _events = EventChannel<WatchlistEvent>()
    val events = _events.events
    private val _snackbarEvents = EventChannel<SnackbarEvent>()
    val snackbarEvents = _snackbarEvents.events
    private val searchRetry = MutableStateFlow(0)

    private var pollingJob: Job? = null
    private var watchlistJob: Job? = null
    private val mutationMutex = Mutex()
    private var observedItems: List<WatchlistItem> = emptyList()
    private var pendingOrder: List<String>? = null
    private var pendingRemovals: Set<String> = emptySet()
    private var orderRevision = 0L

    init {
        observeWatchlist()
        observeLocalEntryCount()
        observeSearchQuery()
        refreshQuotes()
        startPolling()
    }

    fun onIntent(intent: WatchlistIntent) {
        when (intent) {
            is WatchlistIntent.QueryChanged -> {
                _uiState.update {
                    if (it.query == intent.query) {
                        it
                    } else {
                        it.copy(
                            query = intent.query,
                            searchResults = emptyList(),
                            searchQuotes = emptyMap(),
                            isSearching = intent.query.isNotBlank(),
                            searchError = null,
                        )
                    }
                }
            }

            is WatchlistIntent.AddResult -> {
                addResult(intent.asset)
            }

            is WatchlistIntent.RemoveItem -> {
                removeItem(intent.quoteId)
            }

            is WatchlistIntent.CommitOrder -> {
                commitOrder(intent.quoteIds)
            }

            WatchlistIntent.ToggleEdit -> {
                toggleEdit()
            }

            WatchlistIntent.RetrySearch -> {
                _uiState.update {
                    it.copy(isSearching = it.query.isNotBlank(), searchError = null)
                }
                searchRetry.update { it + 1 }
            }

            WatchlistIntent.RetryLoad -> {
                watchlistJob?.cancel()
                _uiState.update { it.copy(isLoading = true, loadError = null) }
                observeWatchlist()
            }
        }
    }

    private fun observeWatchlist() {
        watchlistJob =
            viewModelScope.launch {
                var errorReported = false
                getWatchlist()
                    .retryWhen { error, _ ->
                        val hasItems = _uiState.value.items.isNotEmpty()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                loadError = if (hasItems) null else error.toFailure(),
                            )
                        }
                        if (hasItems && !errorReported) {
                            errorReported = true
                            _snackbarEvents.send(SnackbarEvent.Error(failure = error.toFailure()))
                        }
                        delay(OBSERVE_RETRY_MS.milliseconds)
                        true
                    }
                    .collect { items ->
                        errorReported = false
                        _uiState.update { it.copy(loadError = null) }
                        pendingRemovals = pendingRemovals.intersect(items.map { it.quoteId }.toSet())
                        observedItems = items.filterNot { it.quoteId in pendingRemovals }
                        pendingOrder =
                            pendingOrder?.filter { id ->
                                items.any { it.quoteId == id }
                            }
                        if (items.map { it.quoteId } == pendingOrder) pendingOrder = null
                        updateObservedItems()
                    }
            }
    }

    private fun observeLocalEntryCount() {
        viewModelScope.launch {
            getLocalEntryCount().collect { count ->
                _uiState.update { it.copy(localEntryCount = count) }
            }
        }
    }

    private fun updateObservedItems() {
        _uiState.update { state ->
            val items =
                pendingOrder?.let { order ->
                    val byId = observedItems.associateBy { it.quoteId }
                    order.mapNotNull { byId[it] } + observedItems.filterNot { it.quoteId in order }
                } ?: observedItems
            state.copy(
                items = items,
                isLoading = false,
                editMode = state.editMode && items.isNotEmpty(),
                lastUpdated = items.maxOfOrNull { it.lastUpdated }?.takeIf { it > 0L },
            )
        }
    }

    private fun observeSearchQuery() {
        viewModelScope.launch {
            combine(_uiState.map { it.query }, searchRetry) { query, retry -> query to retry }
                .distinctUntilChanged()
                .collectLatest { (query, _) ->
                    if (query.isBlank()) return@collectLatest
                    // Delay inside collectLatest so a new keystroke cancels work immediately.
                    delay(SEARCH_DEBOUNCE_MS.milliseconds)
                    val results = watchlistAttempt { searchAssets(query) }
                    val assets = results.getOrNull()
                    if (assets == null) {
                        val failure = results.exceptionOrNull()?.toFailure() ?: Failure.Transport.Unknown()
                        _uiState.update { state ->
                            if (state.query != query) {
                                state
                            } else {
                                state.copy(
                                    searchResults = emptyList(),
                                    searchQuotes = emptyMap(),
                                    isSearching = false,
                                    searchError = failure,
                                )
                            }
                        }
                        return@collectLatest
                    }
                    val quoteResult =
                        if (assets.isEmpty()) {
                            Result.success(emptyMap())
                        } else {
                            watchlistAttempt {
                                getBatchQuotes(assets.mapNotNull { it.quoteId.takeIf(String::isNotBlank) })
                                    .associateBy { it.code }
                            }
                        }
                    val quotes = quoteResult.getOrNull()
                    if (quotes == null) {
                        val failure = quoteResult.exceptionOrNull()?.toFailure() ?: Failure.Transport.Unknown()
                        _uiState.update { state ->
                            if (state.query != query) {
                                state
                            } else {
                                state.copy(
                                    searchResults = emptyList(),
                                    searchQuotes = emptyMap(),
                                    isSearching = false,
                                    searchError = failure,
                                )
                            }
                        }
                        return@collectLatest
                    }
                    _uiState.update { state ->
                        if (state.query != query) {
                            state
                        } else {
                            state.copy(
                                searchResults = assets.sortedBy { it.quoteId in state.followedQuoteIds },
                                searchQuotes = quotes,
                                isSearching = false,
                                searchError = null,
                            )
                        }
                    }
                }
        }
    }

    private fun addResult(asset: Asset) {
        if (asset.quoteId.isBlank()) return
        if (asset.quoteId in _uiState.value.followedQuoteIds) return
        if (_uiState.value.isAtLimit) {
            viewModelScope.launch { _events.send(WatchlistEvent.LimitReached(WatchlistRules.MAX_ITEMS)) }
            return
        }

        viewModelScope.launch {
            try {
                val result = mutationMutex.withLock { addToWatchlist(asset) }
                if (result == WatchlistAddResult.Added) {
                    _uiState.update {
                        it.copy(query = "", searchResults = emptyList(), searchQuotes = emptyMap(), isSearching = false)
                    }
                    _events.send(WatchlistEvent.Added(quoteId = asset.quoteId))
                } else if (result == WatchlistAddResult.LimitReached) {
                    _events.send(WatchlistEvent.LimitReached(WatchlistRules.MAX_ITEMS))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.send(SnackbarEvent.Error(failure = e.toFailure()))
            }
        }
    }

    private fun removeItem(quoteId: String) {
        if (_uiState.value.items.none { it.quoteId == quoteId }) return

        viewModelScope.launch {
            try {
                mutationMutex.withLock { removeFromWatchlist(quoteId) }
                // The observer may acknowledge absence before the suspend call returns.
                if (observedItems.any { it.quoteId == quoteId }) {
                    pendingRemovals = pendingRemovals + quoteId
                }
                observedItems = observedItems.filterNot { it.quoteId == quoteId }
                pendingOrder = pendingOrder?.filterNot { it == quoteId }
                _uiState.update { current ->
                    val remaining = current.items.filterNot { it.quoteId == quoteId }
                    current.copy(items = remaining, editMode = current.editMode && remaining.isNotEmpty())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.send(SnackbarEvent.Error(failure = e.toFailure()))
            }
        }
    }

    private fun commitOrder(quoteIds: List<String>) {
        val currentIds = _uiState.value.items.map { it.quoteId }
        if (quoteIds == currentIds) return
        if (quoteIds.size != currentIds.size || quoteIds.toSet() != currentIds.toSet()) return

        val byId = _uiState.value.items.associateBy { it.quoteId }
        pendingOrder = quoteIds.toList()
        val revision = ++orderRevision
        _uiState.update { it.copy(items = quoteIds.mapNotNull { id -> byId[id] }) }
        viewModelScope.launch {
            try {
                mutationMutex.withLock { reorderWatchlist(quoteIds) }
                finishOrderWrite(revision)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (revision == orderRevision) {
                    pendingOrder = null
                    updateObservedItems()
                }
                _snackbarEvents.send(SnackbarEvent.Error(failure = e.toFailure()))
            }
        }
    }

    private fun finishOrderWrite(revision: Long) {
        if (revision != orderRevision) return
        if (observedItems.map { it.quoteId } == pendingOrder) {
            pendingOrder = null
            updateObservedItems()
        } else {
            // A no-op/rejected write may produce no new observation. Never leave the UI
            // permanently optimistic, and do not let an older write roll back a newer one.
            viewModelScope.launch {
                delay(ORDER_ACK_TIMEOUT_MS.milliseconds)
                if (revision == orderRevision && pendingOrder != null) {
                    pendingOrder = null
                    updateObservedItems()
                }
            }
        }
    }

    private fun toggleEdit() {
        val state = _uiState.value
        if (!state.editMode && state.items.isEmpty()) return
        _uiState.update { it.copy(editMode = !it.editMode) }
    }

    private fun refreshQuotes() {
        viewModelScope.launch { watchlistAttempt { fetchQuotes() } }
    }

    private fun startPolling() {
        pollingJob?.cancel()
        pollingJob =
            viewModelScope.launch {
                while (isActive) {
                    val minutes =
                        watchlistAttempt { getRefreshMinutes() }
                            .getOrDefault(DEFAULT_REFRESH_MINUTES)
                    delay(minutes.coerceAtLeast(1).minutes)
                    watchlistAttempt { fetchQuotes() }
                }
            }
    }

    override fun onCleared() {
        pollingJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val ORDER_ACK_TIMEOUT_MS = 1_000L
        const val OBSERVE_RETRY_MS = 1_000L
        const val SEARCH_DEBOUNCE_MS = 300L
        const val DEFAULT_REFRESH_MINUTES = 3
    }
}

data class WatchlistUiState(
    val items: List<WatchlistItem> = emptyList(),
    val isLoading: Boolean = true,
    val loadError: Failure? = null,
    val editMode: Boolean = false,
    val query: String = "",
    val searchResults: List<Asset> = emptyList(),
    val searchQuotes: Map<String, StockQuote> = emptyMap(),
    val isSearching: Boolean = false,
    val searchError: Failure? = null,
    val lastUpdated: Long? = null,
    val localEntryCount: Int = 0,
) {
    val followedQuoteIds: Set<String>
        get() = items.mapTo(mutableSetOf()) { it.quoteId }

    val isSearchPanelVisible: Boolean
        get() = query.isNotBlank()

    val isAtLimit: Boolean
        get() = effectiveItemCount >= WatchlistRules.MAX_ITEMS

    val overLimitCount: Int
        get() = (effectiveItemCount - WatchlistRules.MAX_ITEMS).coerceAtLeast(0)

    private val effectiveItemCount: Int
        get() = maxOf(items.size, localEntryCount)
}

/** Moves [fromIndex] to [toIndex]; out-of-range or no-op moves return the original list. */
internal fun <T> moveItem(
    items: List<T>,
    fromIndex: Int,
    toIndex: Int,
): List<T> {
    if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) return items
    return items.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
}

/** Expected failures are recoverable; coroutine cancellation is never a business failure. */
internal suspend fun <T> watchlistAttempt(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
