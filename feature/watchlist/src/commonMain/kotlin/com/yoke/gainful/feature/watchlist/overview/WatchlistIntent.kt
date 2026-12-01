package com.yoke.gainful.feature.watchlist.overview

import com.yoke.gainful.model.Asset

sealed interface WatchlistIntent {
    data class QueryChanged(val query: String) : WatchlistIntent

    data object ClearQuery : WatchlistIntent

    data class AddResult(val asset: Asset) : WatchlistIntent

    data class RemoveItem(val quoteId: String) : WatchlistIntent

    data class CommitOrder(val quoteIds: List<String>) : WatchlistIntent

    data object ToggleEdit : WatchlistIntent

    data object ToggleShowHoldings : WatchlistIntent

    data object ShowHoldings : WatchlistIntent
}
