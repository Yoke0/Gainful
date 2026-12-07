package com.yoke.gainful.feature.transactions.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.domain.usecase.transaction.DeleteTransactionUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsWithAssetsUseCase
import com.yoke.gainful.domain.usecase.transaction.TransactionWithAsset
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.EventChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TransactionsViewModel internal constructor(
    private val getTransactionsWithAssets: () -> Flow<List<TransactionWithAsset>>,
    private val deleteTransactionAction: suspend (String) -> Unit,
) : ViewModel() {
    constructor(
        getTransactionsWithAssetsUseCase: GetTransactionsWithAssetsUseCase,
        deleteTransactionUseCase: DeleteTransactionUseCase,
    ) : this(
        getTransactionsWithAssets = { getTransactionsWithAssetsUseCase() },
        deleteTransactionAction = { deleteTransactionUseCase(it) },
    )

    private var transactionsJob: Job? = null
    private val _uiState = MutableStateFlow(TransactionsUiState())
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()

    private val _events = EventChannel<TransactionsEvent>()
    val events = _events.events

    init {
        onIntent(TransactionsIntent.LoadTransactions)
    }

    fun onIntent(intent: TransactionsIntent) {
        when (intent) {
            is TransactionsIntent.LoadTransactions -> {
                loadTransactions()
            }

            is TransactionsIntent.SetFilter -> {
                _uiState.update { it.copy(filterType = intent.type) }
            }

            is TransactionsIntent.SetSearchQuery -> {
                _uiState.update { it.copy(searchQuery = intent.query) }
            }

            is TransactionsIntent.SetSearchOpen -> {
                _uiState.update {
                    it.copy(
                        isSearchOpen = intent.open,
                        searchQuery = if (intent.open) it.searchQuery else "",
                    )
                }
            }

            is TransactionsIntent.SelectTransaction -> {
                _uiState.update { it.copy(selectedTransactionId = intent.id) }
            }

            is TransactionsIntent.DismissTransactionDetail -> {
                _uiState.update { it.copy(selectedTransactionId = null) }
            }

            is TransactionsIntent.DeleteTransaction -> {
                deleteTransaction(intent.id)
            }
        }
    }

    private fun loadTransactions() {
        if (transactionsJob?.isActive == true) return
        transactionsJob =
            viewModelScope.launch {
                getTransactionsWithAssets()
                    .map { list ->
                        list.map { item ->
                            val tx = item.transaction
                            TransactionItem(
                                id = tx.id,
                                assetId = tx.assetId,
                                code = item.code,
                                name = item.name,
                                pinYin = item.pinYin,
                                type = tx.type,
                                price = tx.price,
                                quantity = tx.quantity,
                                amount = tx.amount,
                                fee = tx.fee,
                                tradeDate = tx.tradeDate,
                                timestamp = tx.timestamp,
                            )
                        }
                    }.collect { items ->
                        _uiState.update { state ->
                            state.copy(
                                transactions = items,
                                selectedTransactionId =
                                    state.selectedTransactionId?.takeIf { id -> items.any { it.id == id } },
                            )
                        }
                    }
            }
    }

    private fun deleteTransaction(id: String) {
        // Dismiss immediately, but report success only after deletion and sync scheduling complete.
        _uiState.update { it.copy(selectedTransactionId = null) }
        viewModelScope.launch {
            try {
                deleteTransactionAction(id)
                _events.send(TransactionsEvent.Deleted)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(TransactionsEvent.DeleteFailed(e.message))
            }
        }
    }
}

data class TransactionsUiState(
    val transactions: List<TransactionItem> = emptyList(),
    val filterType: TransactionType? = null,
    val searchQuery: String = "",
    val isSearchOpen: Boolean = false,
    val selectedTransactionId: String? = null,
) {
    val selectedTransaction: TransactionItem?
        get() = selectedTransactionId?.let { id -> transactions.firstOrNull { it.id == id } }
}

data class TransactionItem(
    val id: String,
    val assetId: String,
    val code: String,
    val name: String,
    val pinYin: String,
    val type: TransactionType,
    val price: Double,
    val quantity: Double,
    val amount: Double,
    val fee: Double,
    val tradeDate: Long,
    val timestamp: Long,
)
