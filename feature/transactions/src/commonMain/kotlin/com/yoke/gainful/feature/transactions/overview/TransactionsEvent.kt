package com.yoke.gainful.feature.transactions.overview

import com.yoke.gainful.api.rest.Failure

sealed interface TransactionsEvent {
    data object Deleted : TransactionsEvent

    data class DeleteFailed(val failure: Failure?) : TransactionsEvent
}
