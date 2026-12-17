package com.yoke.gainful.feature.transactions.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.common.time.TimeMonitor
import com.yoke.gainful.common.time.TimeSnapshot
import com.yoke.gainful.domain.usecase.asset.InsertAssetUseCase
import com.yoke.gainful.domain.usecase.asset.SearchAssetsUseCase
import com.yoke.gainful.domain.usecase.holding.GetHoldingsDisplayUseCase
import com.yoke.gainful.domain.usecase.transaction.AddTransactionUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.EventChannel
import com.yoke.gainful.ui.SnackbarEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

class AddTransactionViewModel internal constructor(
    private val searchAssets: suspend (String) -> List<Asset>,
    private val addTransaction: suspend (Transaction) -> Unit,
    private val getHoldings: () -> Flow<List<HoldingDisplay>>,
    private val insertAsset: suspend (Asset) -> Unit,
    private val timeMonitor: TimeMonitor,
) : ViewModel() {
    constructor(
        searchAssetsUseCase: SearchAssetsUseCase,
        addTransactionUseCase: AddTransactionUseCase,
        getHoldingsDisplayUseCase: GetHoldingsDisplayUseCase,
        insertAssetUseCase: InsertAssetUseCase,
        timeMonitor: TimeMonitor,
    ) : this(
        searchAssets = { searchAssetsUseCase(it) },
        addTransaction = { addTransactionUseCase(it) },
        getHoldings = { getHoldingsDisplayUseCase() },
        insertAsset = { insertAssetUseCase(it) },
        timeMonitor = timeMonitor,
    )

    private var selectedAssetNeedsInsertion = false
    private val _uiState =
        MutableStateFlow(
            AddTransactionUiState(
                dateTimeMillis = timeMonitor.nowMillis(),
                time = timeMonitor.time.value,
                nowMillis = timeMonitor.nowMillis(),
            ),
        )
    val uiState: StateFlow<AddTransactionUiState> = _uiState.asStateFlow()

    private val _events = EventChannel<SnackbarEvent>()
    val events = _events.events

    init {
        loadHoldings()
        observeSearchQuery()
        viewModelScope.launch {
            timeMonitor.time.collect { snapshot ->
                _uiState.update { it.copy(time = snapshot) }
            }
        }
    }

    fun onIntent(intent: AddTransactionIntent) {
        when (intent) {
            is AddTransactionIntent.SelectType -> onTypeSelected(intent.type)
            is AddTransactionIntent.OpenSearch -> openSearch()
            is AddTransactionIntent.CloseSearch -> closeSearch()
            is AddTransactionIntent.SearchQueryChanged -> onSearchQueryChanged(intent.query)
            is AddTransactionIntent.SelectAssetFromHolding -> onAssetSelectedFromHolding(intent.holding)
            is AddTransactionIntent.SelectAsset -> onAssetSelected(intent.asset)
            is AddTransactionIntent.AmountChanged -> onAmountChanged(intent.amount)
            is AddTransactionIntent.PriceChanged -> onPriceChanged(intent.price)
            is AddTransactionIntent.QuantityChanged -> onQuantityChanged(intent.quantity)
            is AddTransactionIntent.DateTimeChanged -> onDateTimeChanged(intent.dateTimeMillis)
            is AddTransactionIntent.ShowCalendar -> showCalendar()
            is AddTransactionIntent.HideCalendar -> hideCalendar()
            is AddTransactionIntent.SaveTransaction -> saveTransaction()
        }
    }

    private fun loadHoldings() {
        viewModelScope.launch {
            getHoldings().collect { holdings ->
                _uiState.update { state ->
                    state.copy(
                        holdings = holdings,
                        suggestions =
                            state.suggestions.filter { asset ->
                                holdings.none { holding -> asset.conflictsWithHolding(holding) }
                            },
                    )
                }
            }
        }
    }

    private fun onTypeSelected(type: TransactionType) {
        _uiState.update { state ->
            val selectedAsset =
                state.selectedAsset?.takeIf { asset ->
                    type == TransactionType.BUY ||
                        state.holdings.any { holding ->
                            asset.matchesHolding(holding)
                        }
                }
            state.copy(
                type = type,
                selectedAsset = selectedAsset,
                showSearch = false,
                searchQuery = "",
                suggestions = emptyList(),
            )
        }
        validateFields()
    }

    private fun openSearch() {
        _uiState.update {
            it.copy(
                showSearch = true,
                searchQuery = "",
                suggestions = emptyList(),
            )
        }
    }

    private fun closeSearch() {
        _uiState.update {
            it.copy(
                showSearch = false,
                searchQuery = "",
                suggestions = emptyList(),
            )
        }
    }

    private fun onAssetSelectedFromHolding(holding: HoldingDisplay) {
        selectedAssetNeedsInsertion = false
        val asset = holding.toAsset()
        _uiState.update {
            it.copy(
                selectedAsset = asset,
                showSearch = false,
                searchQuery = "",
                suggestions = emptyList(),
            )
        }
        validateFields()
    }

    private fun onAssetSelected(asset: Asset) {
        selectedAssetNeedsInsertion = true
        _uiState.update {
            it.copy(
                selectedAsset = asset,
                showSearch = false,
                searchQuery = "",
                suggestions = emptyList(),
            )
        }
        validateFields()
    }

    private fun observeSearchQuery() {
        viewModelScope.launch {
            _uiState
                .map { Triple(it.searchQuery, it.type, it.showSearch) }
                .distinctUntilChanged()
                .collectLatest { (query, type, showSearch) ->
                    if (query.isBlank() || type != TransactionType.BUY || !showSearch) return@collectLatest
                    // Delay inside collectLatest so a new query cancels an in-flight request immediately.
                    delay(300.milliseconds)
                    try {
                        val results = searchAssets(query)
                        _uiState.update {
                            if (it.searchQuery == query && it.type == type && it.showSearch) {
                                it.copy(
                                    suggestions =
                                        results.filter { asset ->
                                            it.holdings.none { holding -> asset.conflictsWithHolding(holding) }
                                        },
                                )
                            } else {
                                it
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _uiState.update {
                            if (it.searchQuery == query && it.type == type && it.showSearch) {
                                it.copy(suggestions = emptyList())
                            } else {
                                it
                            }
                        }
                    }
                }
        }
    }

    private fun onSearchQueryChanged(query: String) {
        _uiState.update {
            if (it.searchQuery == query) it else it.copy(searchQuery = query, suggestions = emptyList())
        }
    }

    private fun onAmountChanged(amount: String) {
        _uiState.update { it.copy(amount = amount) }
        validateFields()
    }

    private fun onPriceChanged(price: String) {
        _uiState.update { it.copy(price = price) }
        validateFields()
    }

    private fun onQuantityChanged(quantity: String) {
        _uiState.update { it.copy(quantity = quantity) }
        validateFields()
    }

    private fun validateFields() {
        _uiState.update { it.copy(fieldError = it.computeFieldError()) }
    }

    private fun onDateTimeChanged(dateTimeMillis: Long) {
        _uiState.update { it.copy(dateTimeMillis = dateTimeMillis) }
    }

    private fun showCalendar() {
        _uiState.update { it.copy(showCalendar = true, nowMillis = timeMonitor.nowMillis()) }
    }

    private fun hideCalendar() {
        _uiState.update { it.copy(showCalendar = false) }
    }

    private fun saveTransaction() {
        validateFields()
        val state = _uiState.value
        if (!state.canSave) return

        val asset = state.selectedAsset ?: return
        val tradeDateMs = state.dateTimeMillis
        val needsAssetInsertion = selectedAssetNeedsInsertion
        // Set before launching: repeated clicks must not enqueue a second transaction.
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            try {
                if (needsAssetInsertion) insertAsset(asset)
                val isDividend = state.type == TransactionType.DIVIDEND
                val amount = state.amountValue
                val price = if (isDividend) 0.0 else state.priceValue
                val qty = if (isDividend) 0.0 else state.quantityValue

                val transaction =
                    Transaction(
                        id = Uuid.random().toString(),
                        assetId = asset.unifiedCode.ifBlank { asset.code },
                        type = state.type,
                        quantity = qty,
                        price = price,
                        amount = amount,
                        tradeDate = tradeDateMs,
                        timestamp = timeMonitor.nowMillis(),
                    )
                addTransaction(transaction)
                _uiState.update { it.copy(saveSuccess = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(SnackbarEvent.Error(message = e.message))
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }
}

internal fun Asset.matchesHolding(holding: HoldingDisplay): Boolean =
    unifiedCode.ifBlank { code } == holding.assetId &&
        (quoteId.isBlank() || holding.quoteId.isBlank() || quoteId == holding.quoteId)

private fun Asset.conflictsWithHolding(holding: HoldingDisplay): Boolean =
    unifiedCode.ifBlank { code } == holding.assetId &&
        quoteId.isNotBlank() && holding.quoteId.isNotBlank() && quoteId != holding.quoteId

private fun HoldingDisplay.toAsset(): Asset =
    Asset(
        innerCode = code,
        code = code,
        name = name,
        pinYin = pinYin,
        id = assetId,
        jys = "",
        classify = "",
        marketType = "",
        typeName = "",
        securityType = "",
        market = 0,
        typeUS = "",
        quoteId = quoteId,
        unifiedCode = assetId,
    )

data class AddTransactionUiState(
    val type: TransactionType = TransactionType.BUY,
    val selectedAsset: Asset? = null,
    val searchQuery: String = "",
    val suggestions: List<Asset> = emptyList(),
    val showSearch: Boolean = false,
    val holdings: List<HoldingDisplay> = emptyList(),
    val amount: String = "",
    val price: String = "",
    val quantity: String = "",
    val dateTimeMillis: Long,
    val fieldError: FieldError? = null,
    val showCalendar: Boolean = false,
    val saveSuccess: Boolean = false,
    val isSaving: Boolean = false,
    val time: TimeSnapshot,
    val nowMillis: Long,
) {
    val amountValue: Double get() = amount.toDoubleOrNull() ?: 0.0
    val priceValue: Double get() = price.toDoubleOrNull() ?: 0.0
    val quantityValue: Double get() = quantity.toDoubleOrNull() ?: 0.0
    val amountIsValid: Boolean get() = amountValue.isFinite() && amountValue > 0
    val priceIsValid: Boolean get() = priceValue.isFinite() && priceValue > 0
    val quantityIsValid: Boolean
        get() =
            quantityValue.isFinite() && quantityValue > 0 &&
                quantityValue < Long.MAX_VALUE.toDouble() && quantityValue == quantityValue.toLong().toDouble()
    val marketValueIsValid: Boolean get() = (priceValue * quantityValue).isFinite()

    val selectedHolding: HoldingDisplay?
        get() {
            val asset = selectedAsset ?: return null
            return holdings.firstOrNull { asset.matchesHolding(it) }
        }

    val sellQuantityExceedsHolding: Boolean
        get() {
            if (type != TransactionType.SELL) return false
            val holding = selectedHolding ?: return false
            return quantityIsValid && quantityValue > holding.quantity
        }

    val feeValue: Double?
        get() {
            if (type == TransactionType.DIVIDEND) {
                return if (amountIsValid) 0.0 else null
            }
            if (!amountIsValid || !priceIsValid || !quantityIsValid || !marketValueIsValid) return null
            val marketValue = priceValue * quantityValue
            val fee = if (type == TransactionType.BUY) amountValue - marketValue else marketValue - amountValue
            // Treat only machine-roundoff-scale differences as zero, not genuine negative fees.
            val roundoffTolerance = min(1e-9, max(1.0, max(abs(amountValue), abs(marketValue))) * 1e-14)
            return if (abs(fee) <= roundoffTolerance) 0.0 else fee
        }

    val grossValue: Double?
        get() {
            if (type == TransactionType.DIVIDEND) return amountValue.takeIf { amountIsValid }
            if (!priceIsValid || !quantityIsValid || !marketValueIsValid) return null
            return priceValue * quantityValue
        }

    val totalValue: Double? get() = amountValue.takeIf { amountIsValid }

    val hint: AddTransactionHint?
        get() {
            val fee = feeValue
            return when {
                selectedAsset == null -> {
                    AddTransactionHint.SELECT_ASSET
                }

                holdings.any { selectedAsset.conflictsWithHolding(it) } -> {
                    AddTransactionHint.SELECT_ASSET
                }

                type != TransactionType.BUY && selectedHolding == null -> {
                    AddTransactionHint.SELECT_HOLDING
                }

                type == TransactionType.DIVIDEND && !amountIsValid -> {
                    AddTransactionHint.DIVIDEND_AMOUNT
                }

                type != TransactionType.DIVIDEND && !priceIsValid -> {
                    AddTransactionHint.PRICE
                }

                type != TransactionType.DIVIDEND && !quantityIsValid -> {
                    AddTransactionHint.QUANTITY
                }

                type != TransactionType.DIVIDEND && !marketValueIsValid -> {
                    AddTransactionHint.PRICE
                }

                type != TransactionType.DIVIDEND && !amountIsValid -> {
                    AddTransactionHint.AMOUNT
                }

                sellQuantityExceedsHolding -> {
                    AddTransactionHint.OVER_SELL
                }

                fee != null && fee < 0 -> {
                    if (type == TransactionType.BUY) {
                        AddTransactionHint.FEE_NEGATIVE_BUY
                    } else {
                        AddTransactionHint.FEE_NEGATIVE_SELL
                    }
                }

                else -> {
                    null
                }
            }
        }

    val canSave: Boolean get() = !isSaving && !saveSuccess && hint == null

    val amountError: Boolean get() = fieldError == FieldError.AMOUNT || fieldError == FieldError.FEE
    val priceError: Boolean get() = fieldError == FieldError.PRICE
    val quantityError: Boolean get() = fieldError == FieldError.QUANTITY
}
