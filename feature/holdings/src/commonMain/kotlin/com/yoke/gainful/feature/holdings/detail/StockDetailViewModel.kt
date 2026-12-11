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

class StockDetailViewModel internal constructor(
    private val getStockDetail: suspend (String) -> StockDetailResult,
    private val fetchKLines: suspend (String, ChartPeriod) -> List<KLine>,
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
        _uiState.value = StockDetailUiState.Loading(code = stockCode, name = name, pinYin = pinYin)
        loadJob =
            viewModelScope.launch {
                val result =
                    runCatching {
                        val start = TimeSource.Monotonic.markNow()
                        val data = getStockDetail(stockCode)
                        delay((MIN_LOADING_MS - start.elapsedNow().inWholeMilliseconds).coerceAtLeast(0).milliseconds)
                        data
                    }
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                currentCoroutineContext().ensureActive()
                if (generation != loadGeneration) return@launch
                result.onSuccess { data ->
                    quoteId = data.quoteId
                    if (data.kLines.isNotEmpty()) {
                        kLinesCache[ChartPeriod.DAILY] = data.kLines
                    }
                    _uiState.value =
                        StockDetailUiState.Success(
                            code = data.code,
                            name = data.quote?.name ?: data.name,
                            pinYin = data.pinYin,
                            quote = data.quote,
                            position = data.position,
                            transactions = data.transactions,
                            kLines = data.kLines,
                            selectedPeriod = ChartPeriod.DAILY,
                        )
                }.onFailure { e ->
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

    private fun selectPeriod(period: ChartPeriod) {
        val current = _uiState.value as? StockDetailUiState.Success ?: return
        if (current.selectedPeriod == period && (current.kLines.isNotEmpty() || current.isChartLoading)) return

        val request = ++chartRequest
        val generation = loadGeneration
        chartJob?.cancel()
        val cached = kLinesCache[period]
        if (cached != null) {
            _uiState.value = current.copy(selectedPeriod = period, kLines = cached, isChartLoading = false)
            return
        }

        val qid = quoteId
        if (qid == null) {
            _uiState.value = current.copy(selectedPeriod = period, kLines = emptyList(), isChartLoading = false)
            return
        }

        _uiState.value = current.copy(selectedPeriod = period, kLines = emptyList(), isChartLoading = true)
        chartJob =
            viewModelScope.launch {
                val result = runCatching { fetchKLines(qid, period) }
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                currentCoroutineContext().ensureActive()
                if (generation != loadGeneration || request != chartRequest) return@launch
                val kLines = result.getOrDefault(emptyList())
                if (kLines.isNotEmpty()) {
                    kLinesCache[period] = kLines
                }
                val state = _uiState.value
                if (state is StockDetailUiState.Success && state.selectedPeriod == period) {
                    _uiState.value = state.copy(kLines = kLines, isChartLoading = false)
                }
            }
    }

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
        val selectedPeriod: ChartPeriod = ChartPeriod.DAILY,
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
