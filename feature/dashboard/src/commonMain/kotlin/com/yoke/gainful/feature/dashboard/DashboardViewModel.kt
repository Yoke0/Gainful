package com.yoke.gainful.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.toFailure
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.domain.usecase.dashboard.ComputePnlUseCase
import com.yoke.gainful.domain.usecase.dashboard.GetPnlDataUseCase
import com.yoke.gainful.domain.usecase.holding.GetHoldingsDisplayUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.sync.KLineFetchService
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
import kotlinx.coroutines.supervisorScope
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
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
    private val refreshQuotes: suspend (Boolean) -> Unit,
    private val refreshMinutes: Flow<Int>,
    private val lastQuoteRefreshAt: suspend () -> Long = { 0L },
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val syncWidget: suspend () -> Unit,
    private val computePnl: suspend () -> Unit,
    private val warmupKLines: suspend () -> Boolean = { false },
    private val today: () -> LocalDate = { Clock.System.now().toLocalDateTime(TimeZoneContext.System.currentTimeZone()).date },
) : ViewModel() {
    constructor(
        getHoldingsDisplayUseCase: GetHoldingsDisplayUseCase,
        getTransactionsUseCase: GetTransactionsUseCase,
        getPnlDataUseCase: GetPnlDataUseCase,
        getTodayPnlUseCase: GetTodayPnlUseCase,
        assetRepository: AssetRepository,
        stockPriceFetchService: StockPriceFetchService,
        appSettingsRepository: AppSettingsRepository,
        computePnlUseCase: ComputePnlUseCase,
        kLineFetchService: KLineFetchService,
    ) : this(
        getHoldings = { getHoldingsDisplayUseCase() },
        getTransactions = { getTransactionsUseCase() },
        getPnlDataUseCase = getPnlDataUseCase,
        getAssets = { assetRepository.getAssets() },
        refreshQuotes = { force -> stockPriceFetchService.fetchAllHoldings(force) },
        refreshMinutes = appSettingsRepository.appSettings.map { it.refreshMinutes },
        lastQuoteRefreshAt = { appSettingsRepository.appSettings.first().lastQuoteRefreshAt },
        syncWidget = {
            val pnl = getTodayPnlUseCase.compute(title = "", noDataText = "")
            syncWidgetData(pnl)
        },
        computePnl = { computePnlUseCase() },
        warmupKLines = { kLineFetchService.fetchAll() },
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
    private var computeJob: Job? = null
    private var detailJob: Job? = null
    private var widgetJob: Job? = null
    private var lastTransactions: List<Transaction>? = null
    private var kLineWarmupStarted = false

    init {
        observePortfolio()
        resumeOrRefresh()
        viewModelScope.launch {
            refreshMinutes.distinctUntilChanged().drop(1).collect { startPolling() }
        }
    }

    fun onIntent(intent: DashboardIntent) {
        when (intent) {
            DashboardIntent.Refresh -> refresh(force = true)
            DashboardIntent.RetryLoad -> retryLoad()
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
                                if (transactions != lastTransactions) {
                                    lastTransactions = transactions
                                    computeJob?.cancel()
                                    computeJob =
                                        viewModelScope.launch {
                                            computePnl()
                                            loadPnlData()
                                        }
                                }
                                val firstDate = transactions.minByOrNull { it.tradeDate }?.tradeDate?.toLocalDate()
                                val topAssetIds =
                                    holdings.sortedByDescending { it.totalMarketValue }.take(
                                        HOLDING_SPARKLINE_COUNT,
                                    ).map { it.assetId }
                                val sparklineStart = today().minus(HOLDING_SPARKLINE_MONTHS, DateTimeUnit.MONTH)
                                val dailyPnl =
                                    try {
                                        getPnlDataUseCase.getHoldingDailyPnl(transactions, topAssetIds, sparklineStart)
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
                                        loadError = null,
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
                                maybeWarmupKLines()
                            }
                        return@launch
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        val hasData = _uiState.value.hasPortfolioData
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                loadError = if (hasData) null else error.toFailure(),
                            )
                        }
                        if (hasData) {
                            _events.send(SnackbarEvent.Error(failure = error.toFailure()))
                        }
                        delay(RETRY_DELAY_MILLIS.milliseconds)
                    }
                }
            }
    }

    private fun loadPnlData(showLoading: Boolean = true) {
        pnlJob?.cancel()
        val selection = _uiState.value
        val transactions = allTransactions
        val currentDate = today()
        val previousRequest = selection.previousPnlRequest(currentDate)
        val nextRequest = selection.nextPnlRequest(currentDate)
        // Keep the previous grid mounted until the new period arrives; the card animates the swap.
        if (showLoading) {
            _uiState.update { it.copy(isPnlLoading = true) }
        }
        pnlJob =
            viewModelScope.launch {
                try {
                    supervisorScope {
                        // Optional pages must neither delay nor cancel the requested page.
                        listOf(-1 to previousRequest, 1 to nextRequest).forEach { (direction, request) ->
                            if (request != null) {
                                launch {
                                    try {
                                        val data = getPnlDataUseCase(transactions, request.type, request.year, request.month)
                                        currentCoroutineContext().ensureActive()
                                        _uiState.update {
                                            if (direction < 0) it.copy(previousPnlData = data) else it.copy(nextPnlData = data)
                                        }
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (_: Exception) {
                                        // Retain a valid rotated cache if an optional refresh fails.
                                    }
                                }
                            }
                        }
                        val data = getPnlDataUseCase(transactions, selection.selectedPnlPeriod, selection.pnlYear, selection.pnlMonth)
                        currentCoroutineContext().ensureActive()
                        _uiState.update { it.copy(pnlData = data, isPnlLoading = false) }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    currentCoroutineContext().ensureActive()
                    _uiState.update { state ->
                        val shownPeriod = state.pnlData?.period
                        state.copy(
                            selectedPnlPeriod = shownPeriod?.type ?: state.selectedPnlPeriod,
                            pnlYear = shownPeriod?.year ?: state.pnlYear,
                            pnlMonth =
                                if (shownPeriod?.type == PnlPeriodType.MONTH) {
                                    state.pnlMonth
                                } else {
                                    shownPeriod?.month ?: state.pnlMonth
                                },
                            previousPnlData = null,
                            nextPnlData = null,
                            isPnlLoading = false,
                        )
                    }
                    _events.send(SnackbarEvent.Error(failure = error.toFailure()))
                }
            }
    }

    private fun retryLoad() {
        portfolioJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        observePortfolio()
    }

    /** Resume the persisted quote refresh countdown; refresh immediately only when the interval elapsed. */
    private fun resumeOrRefresh() {
        viewModelScope.launch {
            val intervalSeconds =
                try {
                    refreshMinutes.first().coerceAtLeast(1) * 60
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    DEFAULT_REFRESH_SECONDS
                }
            val lastRefreshAt =
                try {
                    lastQuoteRefreshAt()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    0L
                }
            val elapsedSeconds =
                if (lastRefreshAt <= 0L) {
                    Long.MAX_VALUE
                } else {
                    ((nowMillis() - lastRefreshAt) / 1000).coerceAtLeast(0L)
                }
            val remainingSeconds =
                (intervalSeconds - elapsedSeconds).coerceIn(0L, intervalSeconds.toLong()).toInt()
            if (remainingSeconds > 0) {
                startPolling(remainingSeconds)
            } else {
                refresh(force = false)
            }
        }
    }

    private fun startPolling(initialRemainingSeconds: Int? = null) {
        pollingJob?.cancel()
        pollingJob =
            viewModelScope.launch {
                var remainingSeconds = initialRemainingSeconds
                while (isActive) {
                    val minutes = refreshMinutes.first().coerceAtLeast(1)
                    val countdownStart = remainingSeconds?.coerceIn(1, minutes * 60) ?: (minutes * 60)
                    for (remaining in countdownStart downTo 1) {
                        _countdown.value = remaining
                        delay(1000.milliseconds)
                    }
                    _countdown.value = 0
                    fetchQuotes(force = false)
                    remainingSeconds = null
                }
            }
    }

    private fun maybeWarmupKLines() {
        if (kLineWarmupStarted || allTransactions.isEmpty()) return
        kLineWarmupStarted = true
        viewModelScope.launch {
            try {
                if (!warmupKLines()) return@launch
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                return@launch
            }
            computeJob?.cancel()
            try {
                computePnl()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                return@launch
            }
            loadPnlData(showLoading = false)
        }
    }

    /** Stop the old timer before a manual refresh so it cannot race the new interval. */
    private fun refresh(force: Boolean) {
        if (_isRefreshing.value || refreshJob?.isActive == true) return
        pollingJob?.cancel()
        refreshJob =
            viewModelScope.launch {
                _countdown.value = 0
                fetchQuotes(force = force)
                if (portfolioJob?.isActive != true) observePortfolio()
                startPolling()
            }
    }

    private suspend fun fetchQuotes(force: Boolean) {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        try {
            refreshQuotes(force)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            _events.send(SnackbarEvent.Error(failure = error.toFailure()))
        } finally {
            _isRefreshing.value = false
        }
    }

    private fun selectPnlPeriod(periodType: PnlPeriodType) {
        if (_uiState.value.selectedPnlPeriod == periodType) return
        dismissPnlDetail()
        val state = _uiState.value
        val currentDate = today()
        val currentMonth = LocalDate(currentDate.year, currentDate.month.ordinal + 1, 1)
        val firstMonth = LocalDate(state.firstTransactionYear, state.firstTransactionMonth, 1).coerceAtMost(currentMonth)
        val anchor = LocalDate(state.pnlYear, state.pnlMonth, 1).coerceIn(firstMonth, currentMonth)
        _uiState.update {
            it.copy(
                selectedPnlPeriod = periodType,
                pnlYear = if (periodType == PnlPeriodType.DAY || periodType == PnlPeriodType.WEEK) anchor.year else it.pnlYear,
                pnlMonth =
                    if (periodType == PnlPeriodType.DAY || periodType == PnlPeriodType.WEEK) anchor.month.ordinal + 1 else it.pnlMonth,
                previousPnlData = null,
                nextPnlData = null,
            )
        }
        loadPnlData()
    }

    private fun navigatePnlPeriod(direction: Int) {
        if (direction != -1 && direction != 1) return
        val state = _uiState.value
        val target =
            if (direction < 0) {
                state.previousPnlRequest(today())
            } else {
                state.nextPnlRequest(today())
            } ?: return
        val cached = (if (direction < 0) state.previousPnlData else state.nextPnlData)?.takeIf { target.matches(it.period) }
        val currentRequest = PnlPeriodRequest(state.selectedPnlPeriod, state.pnlYear, state.pnlMonth)
        val shownCurrent = state.pnlData?.takeIf { currentRequest.matches(it.period) }
        val newPrevious = if (direction > 0) shownCurrent else null
        val newNext = if (direction < 0) shownCurrent else null
        dismissPnlDetail()
        // Use the preloaded neighbour immediately so the pager can finish its snap without a
        // loading placeholder or a second content transition.
        _uiState.update {
            it.copy(
                selectedPnlPeriod = target.type,
                pnlYear = target.year,
                pnlMonth = if (target.type == PnlPeriodType.MONTH) state.pnlMonth else target.month,
                pnlData = cached ?: it.pnlData,
                previousPnlData = newPrevious,
                nextPnlData = newNext,
                isPnlLoading = cached == null,
            )
        }
        loadPnlData(showLoading = cached == null)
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
                    _events.send(SnackbarEvent.Error(failure = error.toFailure()))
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

    private fun Long.toLocalDate(): LocalDate =
        Instant.fromEpochMilliseconds(
            this,
        ).toLocalDateTime(TimeZoneContext.System.currentTimeZone()).date

    private companion object {
        const val DEFAULT_REFRESH_SECONDS = 180
        const val HOLDING_SPARKLINE_COUNT = 5
        const val HOLDING_SPARKLINE_MONTHS = 3
        const val RETRY_DELAY_MILLIS = 1000L
    }
}
