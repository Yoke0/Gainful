package com.yoke.gainful.feature.watchlist.overview

sealed interface WatchlistEvent {
    data class Added(val quoteId: String) : WatchlistEvent

    data class LimitReached(val limit: Int) : WatchlistEvent
}
