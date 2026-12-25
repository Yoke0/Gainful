package com.yoke.gainful.model

/**
 * Account-scoped watchlist sync state. The local list and times are what the UI observes;
 * the base list/times/version are the last snapshot confirmed by the server.
 */
data class WatchlistSyncState(
    val localQuoteIds: List<String>,
    val localFollowedAt: Map<String, Long>,
    val baseQuoteIds: List<String>,
    val baseFollowedAt: Map<String, Long>,
    val baseVersion: Long,
    val lastSyncedAt: Long,
) {
    val hasPendingChanges: Boolean
        get() =
            localQuoteIds != baseQuoteIds ||
                localQuoteIds.any { quoteId ->
                    (localFollowedAt[quoteId] ?: 0L) != (baseFollowedAt[quoteId] ?: 0L)
                }
}
