package com.yoke.gainful.model

/**
 * One watchlist entry. [followedAt] is epoch milliseconds; 0 means unknown.
 */
data class WatchlistEntry(
    val quoteId: String,
    val followedAt: Long = 0L,
)

enum class WatchlistAddResult {
    Added,
    AlreadyPresent,
    LimitReached,
}
