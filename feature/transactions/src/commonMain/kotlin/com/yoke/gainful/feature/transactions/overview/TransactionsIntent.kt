package com.yoke.gainful.feature.transactions.overview

import com.yoke.gainful.model.TransactionType

sealed interface TransactionsIntent {
    data object LoadTransactions : TransactionsIntent

    data class SetFilter(val type: TransactionType?) : TransactionsIntent

    data class SetSearchQuery(val query: String) : TransactionsIntent

    data class SetSearchOpen(val open: Boolean) : TransactionsIntent

    data class SelectTransaction(val id: String) : TransactionsIntent

    data object DismissTransactionDetail : TransactionsIntent

    data class DeleteTransaction(val id: String) : TransactionsIntent
}
