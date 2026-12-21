package com.yoke.gainful.feature.holdings.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.domain.usecase.holding.GetStockDetailUseCase
import com.yoke.gainful.domain.usecase.holding.StockDetailResult
import com.yoke.gainful.model.ChartPeriod
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.StockPositionSummary
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

enum class TradeFilter {
    ALL,
    BUY,
    SELL,
    DIVIDEND,
}

enum class DailyChartView {
    LINE,
    CANDLE,
}

class StockDetailViewModel internal constructor(
    private val getStockDetail: suspend (String) -> StockDetailResult,
    private val fetchKLines: suspend (String, ChartPeriod) -> List<KLine>,
    private val getCachedDetail: suspend (String) -> StockDetailResult? = { null },
    private val getCachedKLines: suspend (String, ChartPeriod) -> List<KLine> = { _, _ -> emptyList() },
    private val stockCode: String,
    stockName: String,
    stockPinYin: String,
) : ViewModel() {
    constructor(
        getStockDetailUseCase: GetStockDetailUseCase,
        stockCode: String,
        stockName: String,
        stockPinYin: String,
    ) : this(
        getStockDetail = { getStockDetailUseCase(it) },
        fetchKLines = { quoteId, period -> getStockDetailUseCase.fetchKLines(quoteId, period) },
        getCachedDetail = { getStockDetailUseCase.getCachedDetail(it) },
        getCachedKLines = { quoteId, period -> getStockDetailUseCase.getCachedKLines(quoteId, period) },
        stockCode = stockCode,
        stockName = stockName,
        stockPinYin = stockPinYin,
    )

    private val _uiState =
        MutableStateFlow<StockDetailUiState>(
            StockDetailUiState.Loading(code = stockCode, name = stockName, pinYin = stockPinYin),
        )
    val uiState: StateFlow<StockDetailUiState> = _uiState.asStateFlow()

    private var quoteId: String? = null
    private val kLinesCache = mutableMapOf<ChartPeriod, List<KLine>>()
    private var mainDailyPending = false
    private var loadJob: Job? = null
    private var chartJob: Job? = null
    private var loadGeneration = 0L
    private var chartRequest = 0L

    init {
        onIntent(StockDetailIntent.LoadData)
    }

    fun onIntent(intent: StockDetailIntent) {
        when (intent) {
            is StockDetailIntent.LoadData -> loadData()
            is StockDetailIntent.SelectPeriod -> selectPeriod(intent.period)
            is StockDetailIntent.SelectDailyChart -> selectDailyChart(intent.view)
            is StockDetailIntent.Retry -> loadData()
            is StockDetailIntent.SelectTradeFilter -> selectTradeFilter(intent.filter)
            is StockDetailIntent.ToggleTradeExpanded -> toggleTradeExpanded(intent.transactionId)
            is StockDetailIntent.HighlightTrade -> highlightTrade(intent.transactionId)
            is StockDetailIntent.ConsumeTradeHighlight -> consumeTradeHighlight()
        }
    }

    private fun loadData() {
        val current = _uiState.value
        val (name, pinYin) =
            when (current) {
                is StockDetailUiState.Loading -> current.name to current.pinYin
                is StockDetailUiState.Error -> current.name to current.pinYin
                is StockDetailUiState.Success -> current.name to current.pinYin
            }
        val generation = ++loadGeneration
        ++chartRequest
        loadJob?.cancel()
        chartJob?.cancel()
        quoteId = null
        kLinesCache.clear()
        mainDailyPending = true
        _uiState.value = StockDetailUiState.Loading(code = stockCode, name = name, pinYin = pinYin)
        loadJob =
            viewModelScope.launch {
                val start = TimeSource.Monotonic.markNow()
                val cached = runCatching { getCachedDetail(stockCode) }
                cached.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                currentCoroutineContext().ensureActive()
                if (generation != loadGeneration) return@launch
                val cachedDetail = cached.getOrNull()
                var hasCache = false
                if (cachedDetail != null && cachedDetail.hasDisplayableCache()) {
                    applyResult(cachedDetail, resetUi = true)
                    hasCache = true
                }

                val result = runCatching { getStockDetail(stockCode) }
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                currentCoroutineContext().ensureActive()
                if (generation != loadGeneration) return@launch
                mainDailyPending = false
                val state = _uiState.value as? StockDetailUiState.Success
                if (state?.selectedPeriod == ChartPeriod.DAILY) {
                    _uiState.value = state.copy(isChartLoading = false)
                }
                result
                    .onSuccess { data ->
                        if (!hasCache) {
                            delay(
                                (MIN_LOADING_MS - start.elapsedNow().inWholeMilliseconds)
                                    .coerceAtLeast(0)
                                    .milliseconds,
                            )
                            currentCoroutineContext().ensureActive()
                            if (generation != loadGeneration) return@launch
                        }
                        applyResult(data, resetUi = !hasCache)
                    }.onFailure { e ->
                        if (!hasCache) {
                            _uiState.value =
                                StockDetailUiState.Error(
                                    code = stockCode,
                                    name = name,
                                    pinYin = pinYin,
                                    errorMessage = e.message ?: "Unknown error",
                                )
                        }
                    }
            }
    }

    private fun applyResult(
        result: StockDetailResult,
        resetUi: Boolean,
    ) {
        val previous = _uiState.value as? StockDetailUiState.Success
        quoteId = result.quoteId
        if (result.kLines.isNotEmpty()) {
            kLinesCache[ChartPeriod.DAILY] = result.kLines
        }

        val selectedPeriod = if (resetUi) ChartPeriod.DAILY else previous?.selectedPeriod ?: ChartPeriod.DAILY
        val kLines =
            when {
                selectedPeriod == ChartPeriod.DAILY -> result.kLines.ifEmpty { previous?.kLines.orEmpty() }
                else -> kLinesCache[selectedPeriod] ?: previous?.kLines.orEmpty()
            }
        val base = if (resetUi) null else previous

        _uiState.value =
            StockDetailUiState.Success(
                code = result.code,
                name = result.quote?.name ?: result.name,
                pinYin = result.pinYin,
                quote = result.quote ?: previous?.quote,
                position = result.position,
                transactions = result.transactions,
                kLines = kLines,
                holdingDays = result.holdingDays,
                selectedPeriod = selectedPeriod,
                dailyChartView = base?.dailyChartView ?: DailyChartView.LINE,
                isChartLoading =
                    if (selectedPeriod == ChartPeriod.DAILY) mainDailyPending else previous?.isChartLoading ?: false,
                tradeFilter = base?.tradeFilter ?: TradeFilter.ALL,
                expandedTradeId = base?.expandedTradeId,
                highlightedTradeId = base?.highlightedTradeId,
                highlightNonce = base?.highlightNonce ?: 0,
            )
    }

    private fun selectPeriod(period: ChartPeriod) {
        val current = _uiState.value as? StockDetailUiState.Success ?: return
        selectPeriod(period, dailyChartView = current.dailyChartView)
    }

    private fun selectDailyChart(view: DailyChartView) {
        val current = _uiState.value as? StockDetailUiState.Success ?: return
        if (current.selectedPeriod == ChartPeriod.DAILY && (current.kLines.isNotEmpty() || current.isChartLoading)) {
            if (current.dailyChartView != view) {
                _uiState.value = current.copy(dailyChartView = view)
            }
            return
        }
        selectPeriod(ChartPeriod.DAILY, dailyChartView = view)
    }

    private fun selectPeriod(
        period: ChartPeriod,
        dailyChartView: DailyChartView,
    ) {
        val current = _uiState.value as? StockDetailUiState.Success ?: return
        if (current.selectedPeriod == period && (current.kLines.isNotEmpty() || current.isChartLoading)) {
            if (current.dailyChartView != dailyChartView) {
                _uiState.value = current.copy(dailyChartView = dailyChartView)
            }
            return
        }

        val request = ++chartRequest
        val generation = loadGeneration
        chartJob?.cancel()
        val cached = kLinesCache[period]
        // The detail refresh owns DAILY until it completes; avoid racing a second DAILY fetch.
        if (period == ChartPeriod.DAILY && mainDailyPending) {
            _uiState.value =
                current.copy(
                    selectedPeriod = period,
                    dailyChartView = dailyChartView,
                    kLines = cached.orEmpty(),
                    isChartLoading = true,
                )
            return
        }

        val qid = quoteId
        if (qid == null) {
            _uiState.value =
                current.copy(
                    selectedPeriod = period,
                    dailyChartView = dailyChartView,
                    kLines = emptyList(),
                    isChartLoading = false,
                )
            return
        }

        _uiState.value =
            current.copy(
                selectedPeriod = period,
                dailyChartView = dailyChartView,
                kLines = cached.orEmpty(),
                isChartLoading = true,
            )
        chartJob =
            viewModelScope.launch {
                val cachedFromDb = runCatching { getCachedKLines(qid, period) }
                cachedFromDb.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                currentCoroutineContext().ensureActive()
                if (generation != loadGeneration || request != chartRequest) return@launch
                val localKLines = cached.orEmpty().ifEmpty { cachedFromDb.getOrDefault(emptyList()) }
                if (localKLines.isNotEmpty()) {
                    kLinesCache[period] = localKLines
                    publishChart(period, localKLines, isChartLoading = true)
                }

                val result = runCatching { fetchKLines(qid, period) }
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                currentCoroutineContext().ensureActive()
                if (generation != loadGeneration || request != chartRequest) return@launch
                val refreshed = result.getOrDefault(emptyList())
                val kLines = refreshed.ifEmpty { localKLines }
                if (kLines.isNotEmpty()) {
                    kLinesCache[period] = kLines
                }
                publishChart(period, kLines, isChartLoading = false)
            }
    }

    private fun publishChart(
        period: ChartPeriod,
        kLines: List<KLine>,
        isChartLoading: Boolean,
    ) {
        val state = _uiState.value
        if (state is StockDetailUiState.Success && state.selectedPeriod == period) {
            _uiState.value = state.copy(kLines = kLines, isChartLoading = isChartLoading)
        }
    }

    private fun StockDetailResult.hasDisplayableCache(): Boolean = quote != null || kLines.isNotEmpty()

    private fun selectTradeFilter(filter: TradeFilter) {
        val current = _uiState.value as? StockDetailUiState.Success ?: return
        _uiState.value =
            current.copy(
                tradeFilter = filter,
                expandedTradeId = null,
                highlightedTradeId = null,
            )
    }

    private fun toggleTradeExpanded(transactionId: String) {
        val current = _uiState.value as? StockDetailUiState.Success ?: return
        val trade = current.transactions.firstOrNull { it.id == transactionId } ?: return
        if (trade.type == TransactionType.DIVIDEND) return
        _uiState.value =
            current.copy(
                expandedTradeId = if (current.expandedTradeId == transactionId) null else transactionId,
            )
    }

    private fun highlightTrade(transactionId: String) {
        val current = _uiState.value as? StockDetailUiState.Success ?: return
        val trade = current.transactions.firstOrNull { it.id == transactionId } ?: return
        if (trade.type == TransactionType.DIVIDEND) return
        _uiState.value =
            current.copy(
                tradeFilter = TradeFilter.ALL,
                expandedTradeId = transactionId,
                highlightedTradeId = transactionId,
                highlightNonce = current.highlightNonce + 1,
            )
    }

    private fun consumeTradeHighlight() {
        val current = _uiState.value as? StockDetailUiState.Success ?: return
        if (current.highlightedTradeId == null) return
        _uiState.value = current.copy(highlightedTradeId = null)
    }

    companion object {
        private const val MIN_LOADING_MS = 800L
    }
}

sealed interface StockDetailUiState {
    val code: String
    val name: String
    val pinYin: String

    data class Loading(
        override val code: String,
        override val name: String,
        override val pinYin: String,
    ) : StockDetailUiState

    data class Error(
        override val code: String,
        override val name: String,
        override val pinYin: String,
        val errorMessage: String,
    ) : StockDetailUiState

    data class Success(
        override val code: String,
        override val name: String,
        override val pinYin: String,
        val quote: StockQuote? = null,
        val position: StockPositionSummary = StockPositionSummary(),
        val transactions: List<Transaction> = emptyList(),
        val kLines: List<KLine> = emptyList(),
        val holdingDays: Int? = null,
        val selectedPeriod: ChartPeriod = ChartPeriod.DAILY,
        val dailyChartView: DailyChartView = DailyChartView.LINE,
        val isChartLoading: Boolean = false,
        val tradeFilter: TradeFilter = TradeFilter.ALL,
        val expandedTradeId: String? = null,
        val highlightedTradeId: String? = null,
        val highlightNonce: Int = 0,
    ) : StockDetailUiState {
        val hasQuote: Boolean
            get() = quote?.latestPrice?.let { it > 0.0 && it.isFinite() } == true

        val price: Double
            get() = quote?.latestPrice ?: 0.0

        val open: Double
            get() = quote?.open ?: 0.0

        val high: Double
            get() = quote?.high ?: 0.0

        val low: Double
            get() = quote?.low ?: 0.0

        val preClose: Double
            get() = quote?.preClose ?: 0.0

        val volume: Long
            get() = quote?.volume ?: 0L

        val turnover: Double
            get() = quote?.turnover ?: 0.0

        val totalMarketCap: Double
            get() = quote?.totalMarketCap ?: 0.0

        val circulatingMarketCap: Double
            get() = quote?.circulatingMarketCap ?: 0.0

        val pb: Double
            get() = quote?.pb ?: 0.0

        val turnoverRate: Double
            get() = quote?.turnoverRate ?: 0.0

        val amplitude: Double
            get() = quote?.amplitude ?: 0.0

        val peDynamic: Double
            get() = quote?.peDynamic ?: 0.0

        val industry: String
            get() = quote?.industry.orEmpty()

        val changePercent: Double
            get() = quote?.changePercent ?: 0.0

        val changeAmount: Double
            get() = quote?.changeAmount ?: 0.0

        val marketValue: Double
            get() = if (hasQuote) price * position.quantity else 0.0

        val totalGain: Double
            get() = -position.totalBuys + position.totalSells + position.totalDividends + marketValue

        val totalCost: Double
            get() = position.averageCost * position.quantity

        val totalGainPercent: Double
            get() = if (totalCost > 0.0) totalGain / totalCost * 100 else 0.0

        /** Positive when the price is below diluted cost, negative when it is above. */
        val breakEvenPercent: Double?
            get() =
                if (hasQuote && position.averageCost.isFinite() && position.averageCost > 0.0) {
                    (position.averageCost / price - 1.0) * 100.0
                } else {
                    null
                }

        val isAboveBreakEven: Boolean
            get() = hasQuote && position.averageCost.isFinite() && position.averageCost > 0.0 && price > position.averageCost

        /** Market movement plus today's cash flows, matching [HoldingDisplay.dayPnl]. */
        val todayPnl: Double?
            get() =
                quote?.takeIf { hasQuote }?.let { currentQuote ->
                    currentQuote.changeAmount * position.quantity +
                        currentQuote.preClose * (position.todayBuyQuantity - position.todaySellQuantity) +
                        position.todaySellAmount - position.todayBuyAmount
                }

        val filteredTransactions: List<Transaction>
            get() =
                when (tradeFilter) {
                    TradeFilter.ALL -> transactions
                    TradeFilter.BUY -> transactions.filter { it.type == TransactionType.BUY }
                    TradeFilter.SELL -> transactions.filter { it.type == TransactionType.SELL }
                    TradeFilter.DIVIDEND -> transactions.filter { it.type == TransactionType.DIVIDEND }
                }
    }
}
