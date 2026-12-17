package com.yoke.gainful.feature.holdings.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.common.time.TimeMonitor
import com.yoke.gainful.domain.usecase.holding.GetClosedPositionsUseCase
import com.yoke.gainful.domain.usecase.holding.GetHoldingsDisplayUseCase
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsByAssetUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsUseCase
import com.yoke.gainful.model.ClosedPosition
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.EventChannel
import com.yoke.gainful.ui.SnackbarEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HoldingsViewModel internal constructor(
    private val getHoldings: () -> Flow<List<HoldingDisplay>>,
    private val getClosed: () -> Flow<List<ClosedPosition>>,
    private val getTransactions: () -> Flow<List<Transaction>>,
    private val getTransactionsByAsset: (String) -> Flow<List<Transaction>>,
    private val refreshQuotes: suspend (List<String>) -> Int,
    private val timeMonitor: TimeMonitor,
) : ViewModel() {
    constructor(
        getHoldingsDisplayUseCase: GetHoldingsDisplayUseCase,
        getClosedPositionsUseCase: GetClosedPositionsUseCase,
        getTransactionsUseCase: GetTransactionsUseCase,
        getTransactionsByAssetUseCase: GetTransactionsByAssetUseCase,
        ensureQuotesUseCase: EnsureQuotesUseCase,
        timeMonitor: TimeMonitor,
    ) : this(
        getHoldings = { getHoldingsDisplayUseCase() },
        getClosed = { getClosedPositionsUseCase() },
        getTransactions = { getTransactionsUseCase() },
        getTransactionsByAsset = { assetId -> getTransactionsByAssetUseCase(assetId) },
        refreshQuotes = { quoteIds -> ensureQuotesUseCase(quoteIds, force = true) },
        timeMonitor = timeMonitor,
    )

    private val sort = MutableStateFlow(HoldingsSort.Quantity)
    private val isRefreshing = MutableStateFlow(false)
    private val isAllocationOpen = MutableStateFlow(false)
    private val selectedDetail = MutableStateFlow<SelectedDetail?>(null)

    private val _events = EventChannel<SnackbarEvent>()
    val events = _events.events

    private val _refreshEvents = EventChannel<HoldingsEvent>()
    val refreshEvents = _refreshEvents.events

    private val holdingsFlow =
        getHoldings().catch { error ->
            _events.send(SnackbarEvent.Error(error.message))
            emit(emptyList())
        }

    private val closedFlow =
        getClosed().catch { error ->
            _events.send(SnackbarEvent.Error(error.message))
            emit(emptyList())
        }

    private val transactionsFlow =
        getTransactions().catch { error ->
            _events.send(SnackbarEvent.Error(error.message))
            emit(emptyList())
        }

    private val portfolioFlow =
        combine(holdingsFlow, closedFlow, transactionsFlow) { holdings, closed, transactions ->
            Portfolio(
                holdings = holdings,
                closed = closed,
                totalBuys = transactions.filter { it.type == TransactionType.BUY }.sumOf { it.amount },
                totalSells = transactions.filter { it.type == TransactionType.SELL }.sumOf { it.amount },
                totalDividends = transactions.filter { it.type == TransactionType.DIVIDEND }.sumOf { it.amount },
            )
        }

    private val modalFlow =
        selectedDetail.flatMapLatest { selection ->
            if (selection == null) {
                flowOf(ModalState(selection = null, transactions = emptyList()))
            } else {
                getTransactionsByAsset(selection.assetId)
                    .map { transactions -> ModalState(selection = selection, transactions = transactions) }
                    .onStart { emit(ModalState(selection = selection, transactions = emptyList())) }
                    .catch { error ->
                        _events.send(SnackbarEvent.Error(error.message))
                        emit(ModalState(selection = selection, transactions = emptyList()))
                    }
            }
        }

    private val preferencesFlow =
        combine(sort, isRefreshing, isAllocationOpen) { sort, refreshing, allocationOpen ->
            Preferences(
                sort = sort,
                isRefreshing = refreshing,
                isAllocationOpen = allocationOpen,
            )
        }

    val uiState: StateFlow<HoldingsUiState> =
        combine(portfolioFlow, preferencesFlow, modalFlow, timeMonitor.time) { portfolio, preferences, modal, time ->
            val totalValue = portfolio.holdings.sumOf { it.totalMarketValue }
            // Use every transaction, including dividend-only assets and fully closed positions.
            // Closed display rows can update independently and must not duplicate cash flows.
            val totalPnl = totalValue - portfolio.totalBuys + portfolio.totalSells + portfolio.totalDividends
            val totalBuys = portfolio.totalBuys
            val totalDayPnl = portfolio.holdings.sumOf { it.dayPnl }
            val previousValue = totalValue - totalDayPnl

            HoldingsUiState(
                holdings = portfolio.holdings.sortedBySort(preferences.sort),
                closedPositions = portfolio.closed.sortedByDescending { it.lastSellDate },
                totalValue = totalValue,
                totalPnl = totalPnl,
                totalPnlPct = if (totalBuys > 0) (totalPnl / totalBuys) * 100 else 0.0,
                totalDayPnl = totalDayPnl,
                totalDayPnlPct = if (previousValue > 0) (totalDayPnl / previousValue) * 100 else 0.0,
                sort = preferences.sort,
                isRefreshing = preferences.isRefreshing,
                isAllocationOpen = preferences.isAllocationOpen,
                selectedDetail = modal.selection,
                detailTransactions = modal.transactions,
                time = time,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HoldingsUiState(time = timeMonitor.time.value),
        )

    fun onIntent(intent: HoldingsIntent) {
        when (intent) {
            HoldingsIntent.Refresh -> refresh()
            is HoldingsIntent.SetSort -> sort.value = intent.sort
            is HoldingsIntent.OpenHoldingDetail -> selectedDetail.value = SelectedDetail.Holding(intent.assetId)
            is HoldingsIntent.OpenClosedDetail -> selectedDetail.value = SelectedDetail.Closed(intent.assetId)
            HoldingsIntent.DismissDetail -> selectedDetail.value = null
            HoldingsIntent.OpenAllocation -> isAllocationOpen.value = true
            HoldingsIntent.DismissAllocation -> isAllocationOpen.value = false
        }
    }

    private fun refresh() {
        if (!isRefreshing.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            val quoteIds =
                (uiState.value.holdings.map { it.quoteId } + uiState.value.closedPositions.map { it.quoteId })
                    .filter { it.isNotBlank() }
                    .distinct()

            if (quoteIds.isEmpty()) {
                isRefreshing.value = false
                return@launch
            }

            val updated =
                try {
                    refreshQuotes(quoteIds)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    0
                } finally {
                    isRefreshing.value = false
                }

            _refreshEvents.send(if (updated > 0) HoldingsEvent.Refreshed else HoldingsEvent.RefreshFailed)
        }
    }

    private data class Portfolio(
        val holdings: List<HoldingDisplay>,
        val closed: List<ClosedPosition>,
        val totalBuys: Double,
        val totalSells: Double,
        val totalDividends: Double,
    )

    private data class Preferences(
        val sort: HoldingsSort,
        val isRefreshing: Boolean,
        val isAllocationOpen: Boolean,
    )

    private data class ModalState(
        val selection: SelectedDetail?,
        val transactions: List<Transaction>,
    )
}
