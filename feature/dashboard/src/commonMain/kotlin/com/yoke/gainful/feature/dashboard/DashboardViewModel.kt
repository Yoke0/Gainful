package com.yoke.gainful.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.domain.usecase.dashboard.GetPnlDataUseCase
import com.yoke.gainful.domain.usecase.holding.GetHoldingsDisplayUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.sync.StockPriceFetchService
import com.yoke.gainful.ui.EventChannel
import com.yoke.gainful.ui.SnackbarEvent
import com.yoke.gainful.widget.domain.GetTodayPnlUseCase
import com.yoke.gainful.widget.syncWidgetData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class DashboardViewModel internal constructor(
    private val getHoldings: () -> Flow<List<HoldingDisplay>>,
    private val getTransactions: () -> Flow<List<Transaction>>,
    private val getPnlDataUseCase: GetPnlDataUseCase,
    private val getAssets: () -> Flow<List<Asset>>,
    private val refreshQuotes: suspend () -> Unit,
    private val refreshMinutes: Flow<Int>,
    private val syncWidget: suspend () -> Unit,
    private val today: () -> LocalDate = { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date },
) : ViewModel() {
    constructor(
        getHoldingsDisplayUseCase: GetHoldingsDisplayUseCase,
        getTransactionsUseCase: GetTransactionsUseCase,
        getPnlDataUseCase: GetPnlDataUseCase,
        getTodayPnlUseCase: GetTodayPnlUseCase,
        assetRepository: AssetRepository,
        stockPriceFetchService: StockPriceFetchService,
        appSettingsRepository: AppSettingsRepository,
    ) : this(
        getHoldings = { getHoldingsDisplayUseCase() },
        getTransactions = { getTransactionsUseCase() },
        getPnlDataUseCase = getPnlDataUseCase,
        getAssets = { assetRepository.getAssets() },
        refreshQuotes = { stockPriceFetchService.fetchAllHoldings() },
        refreshMinutes = appSettingsRepository.appSettings.map { it.refreshMinutes },
        syncWidget = {
            val pnl = getTodayPnlUseCase.compute(title = "", noDataText = "")
            syncWidgetData(pnl)
        },
    )

    private val _uiState =
        MutableStateFlow(DashboardUiState(pnlYear = today().year, pnlMonth = today().month.ordinal + 1, isLoading = true))
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private val _events = EventChannel<SnackbarEvent>()
    val events = _events.events

    private val _countdown = MutableStateFlow(DEFAULT_REFRESH_SECONDS)
    val countdown: StateFlow<Int> = _countdown.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private var allTransactions: List<Transaction> = emptyList()
    private var pollingJob: Job? = null
    private var portfolioJob: Job? = null
    private var refreshJob: Job? = null
    private var pnlJob: Job? = null
    private var detailJob: Job? = null
    private var widgetJob: Job? = null

    init {
        observePortfolio()
        startPolling()
        viewModelScope.launch {
            refreshMinutes.distinctUntilChanged().drop(1).collect { startPolling() }
        }
    }

    fun onIntent(intent: DashboardIntent) {
        when (intent) {
            DashboardIntent.Refresh -> refresh()
            is DashboardIntent.SelectPnlPeriod -> selectPnlPeriod(intent.periodType)
            is DashboardIntent.NavigatePnlPeriod -> navigatePnlPeriod(intent.direction)
            is DashboardIntent.SelectPnlCell -> selectPnlCell(intent)
            DashboardIntent.DismissPnlDetail -> dismissPnlDetail()
        }
    }

    /** Keep one portfolio collector and retry transient failures without requiring a new screen. */
    private fun observePortfolio() {
        portfolioJob?.cancel()
        portfolioJob =
            viewModelScope.launch {
                while (isActive) {
                    try {
                        combine(getHoldings(), getTransactions()) { holdings, transactions -> holdings to transactions }
                            .collectLatest { (holdings, transactions) ->
                                allTransactions = transactions
                                val firstDate = transactions.minByOrNull { it.tradeDate }?.tradeDate?.toLocalDate()
                                val topAssetIds =
                                    holdings.sortedByDescending { it.totalMarketValue }.take(
                                        HOLDING_SPARKLINE_COUNT,
                                    ).map { it.assetId }
                                val dailyPnl =
                                    try {
                                        getPnlDataUseCase.getHoldingDailyPnl(transactions, topAssetIds, HOLDING_SPARKLINE_DAYS)
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (_: Exception) {
                                        emptyMap()
                                    }
                                currentCoroutineContext().ensureActive()
                                // Update only portfolio fields: quote emissions must not close an open detail sheet.
                                _uiState.update { state ->
                                    state.copy(
                                        isLoading = false,
                                        holdings = holdings,
                                        holdingDailyPnl = dailyPnl,
                                        totalBuys = transactions.filter { it.type == TransactionType.BUY }.sumOf { it.amount },
                                        totalSells = transactions.filter { it.type == TransactionType.SELL }.sumOf { it.amount },
                                        totalDividends = transactions.filter { it.type == TransactionType.DIVIDEND }.sumOf { it.amount },
                                        firstTransactionYear = firstDate?.year ?: today().year,
                                        firstTransactionMonth = firstDate?.month?.ordinal?.plus(1) ?: today().month.ordinal + 1,
                                        firstTransactionDate = firstDate,
                                    )
                                }
                                loadPnlData()
                                syncWidgetDataIfNeeded()
                            }
                        return@launch
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        _uiState.update { it.copy(isLoading = false) }
                        _events.send(SnackbarEvent.Error(message = error.message))
                        delay(RETRY_DELAY_MILLIS)
                    }
                }
            }
    }

    private fun loadPnlData() {
        pnlJob?.cancel()
        val selection = _uiState.value
        val transactions = allTransactions
        pnlJob =
            viewModelScope.launch {
                try {
                    val data = getPnlDataUseCase(transactions, selection.selectedPnlPeriod, selection.pnlYear, selection.pnlMonth)
                    currentCoroutineContext().ensureActive()
                    _uiState.update { it.copy(pnlData = data) }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    _events.send(SnackbarEvent.Error(message = error.message))
                }
            }
    }

    private fun startPolling() {
        pollingJob?.cancel()
        pollingJob =
            viewModelScope.launch {
                while (isActive) {
                    val minutes = refreshMinutes.first().coerceAtLeast(1)
                    for (remaining in minutes * 60 downTo 1) {
                        _countdown.value = remaining
                        delay(1000.milliseconds)
                    }
                    _countdown.value = 0
                    fetchQuotes()
                }
            }
    }

    /** Stop the old timer before a manual refresh so it cannot race the new interval. */
    private fun refresh() {
        if (_isRefreshing.value || refreshJob?.isActive == true) return
        pollingJob?.cancel()
        refreshJob =
            viewModelScope.launch {
                _countdown.value = 0
                fetchQuotes()
                if (portfolioJob?.isActive != true) observePortfolio()
                startPolling()
            }
    }

    private suspend fun fetchQuotes() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        try {
            refreshQuotes()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            _events.send(SnackbarEvent.Error(message = error.message))
        } finally {
            _isRefreshing.value = false
        }
    }

    private fun selectPnlPeriod(periodType: PnlPeriodType) {
        if (_uiState.value.selectedPnlPeriod == periodType) return
        dismissPnlDetail()
        _uiState.update { it.copy(selectedPnlPeriod = periodType, pnlData = null) }
        loadPnlData()
    }

    private fun navigatePnlPeriod(direction: Int) {
        if (direction != -1 && direction != 1) return
        val state = _uiState.value
        val currentDate = today()
        val newDate =
            when (state.selectedPnlPeriod) {
                PnlPeriodType.DAY, PnlPeriodType.WEEK -> LocalDate(state.pnlYear, state.pnlMonth, 1).plus(direction, DateTimeUnit.MONTH)
                PnlPeriodType.MONTH -> LocalDate(state.pnlYear + direction, state.pnlMonth, 1)
                PnlPeriodType.YEAR -> return
            }
        val month = newDate.month.ordinal + 1
        if (state.selectedPnlPeriod == PnlPeriodType.MONTH) {
            if (newDate.year !in state.firstTransactionYear..currentDate.year) return
        } else {
            val firstMonth = LocalDate(state.firstTransactionYear, state.firstTransactionMonth, 1)
            val currentMonth = LocalDate(currentDate.year, currentDate.month.ordinal + 1, 1)
            if (newDate !in firstMonth..currentMonth) return
        }
        dismissPnlDetail()
        _uiState.update { it.copy(pnlYear = newDate.year, pnlMonth = month, pnlData = null) }
        loadPnlData()
    }

    private fun selectPnlCell(intent: DashboardIntent.SelectPnlCell) {
        val state = _uiState.value
        val start =
            when (intent.periodType) {
                PnlPeriodType.DAY -> LocalDate(intent.year, intent.month, intent.day)
                PnlPeriodType.WEEK -> LocalDate(intent.year, intent.month, intent.weekStartDay)
                PnlPeriodType.MONTH -> LocalDate(intent.year, intent.month, 1)
                PnlPeriodType.YEAR -> LocalDate(intent.year, 1, 1)
            }
        val end =
            when (intent.periodType) {
                PnlPeriodType.DAY -> start
                PnlPeriodType.WEEK -> LocalDate(intent.year, intent.month, intent.weekEndDay)
                PnlPeriodType.MONTH -> start.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
                PnlPeriodType.YEAR -> LocalDate(intent.year, 12, 31)
            }
        detailJob?.cancel()
        val transactions = allTransactions
        detailJob =
            viewModelScope.launch {
                try {
                    val holdingsNames = state.holdings.associate { it.assetId to it.name }
                    val assetNames = getAssets().firstOrNull().orEmpty().associate { it.unifiedCode.ifBlank { it.code } to it.name }
                    val details = getPnlDataUseCase.getStockPnlDetails(transactions, start, end, holdingsNames + assetNames)
                    val isNonTradingDay =
                        intent.periodType == PnlPeriodType.DAY &&
                            !getPnlDataUseCase.hasKLineDataForDate(start, transactions)
                    currentCoroutineContext().ensureActive()
                    _uiState.update {
                        it.copy(
                            selectedPnlDate = start,
                            selectedPnlEndDate = end,
                            stockPnlDetails = details,
                            isNonTradingDay = isNonTradingDay,
                        )
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    _events.send(SnackbarEvent.Error(message = error.message))
                }
            }
    }

    private fun dismissPnlDetail() {
        detailJob?.cancel()
        _uiState.update {
            it.copy(selectedPnlDate = null, selectedPnlEndDate = null, stockPnlDetails = emptyList(), isNonTradingDay = false)
        }
    }

    private fun syncWidgetDataIfNeeded() {
        widgetJob?.cancel()
        widgetJob =
            viewModelScope.launch {
                try {
                    syncWidget()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // Widget failures must not stop the dashboard's portfolio observer.
                }
            }
    }

    private fun Long.toLocalDate(): LocalDate = Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.currentSystemDefault()).date

    private companion object {
        const val DEFAULT_REFRESH_SECONDS = 180
        const val HOLDING_SPARKLINE_COUNT = 5
        const val HOLDING_SPARKLINE_DAYS = 22
        const val RETRY_DELAY_MILLIS = 1000L
    }
}
