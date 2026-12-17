package com.yoke.gainful.feature.transactions.overview

sealed interface TransactionsIntent {
    data object LoadTransactions : TransactionsIntent

    data class SetFilter(val filter: TransactionFilter) : TransactionsIntent

    data class SelectTransaction(val id: String) : TransactionsIntent

    data object DismissTransactionDetail : TransactionsIntent

    data class DeleteTransaction(val id: String) : TransactionsIntent
}
