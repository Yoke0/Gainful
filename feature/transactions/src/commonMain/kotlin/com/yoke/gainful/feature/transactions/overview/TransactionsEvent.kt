package com.yoke.gainful.feature.transactions.overview

sealed interface TransactionsEvent {
    data object Deleted : TransactionsEvent

    data class DeleteFailed(val message: String?) : TransactionsEvent
}
