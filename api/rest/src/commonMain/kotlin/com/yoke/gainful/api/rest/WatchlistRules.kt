package com.yoke.gainful.api.rest

/** Shared watchlist validation rules used by the server, sync, and watchlist UI. */
object WatchlistRules {
    const val MAX_ITEMS = 100
    const val MAX_QUOTE_ID_LENGTH = 64

    /** 2000-01-01T00:00:00Z. Earlier non-zero times are treated as unknown. */
    const val MIN_FOLLOWED_AT_MILLIS = 946_684_800_000L

    /** Allowed clock skew for client-supplied follow times. */
    const val MAX_FOLLOWED_AT_FUTURE_SKEW_MILLIS = 86_400_000L

    fun isValidQuoteId(quoteId: String): Boolean =
        quoteId.isNotBlank() &&
            quoteId.length <= MAX_QUOTE_ID_LENGTH &&
            quoteId.none { it.isWhitespace() || it.isISOControl() }
}
