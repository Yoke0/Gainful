package com.yoke.gainful.server.feature.watchlist

import com.yoke.gainful.api.rest.PutWatchlistRequest
import com.yoke.gainful.api.rest.WatchlistItemDto
import com.yoke.gainful.api.rest.WatchlistRules
import com.yoke.gainful.server.infra.http.ValidationException

object WatchlistValidation {
    fun validateAndNormalize(
        request: PutWatchlistRequest,
        nowMillis: Long,
    ): List<WatchlistItemDto> {
        if (request.baseVersion < 0) {
            throw ValidationException("Base version must not be negative")
        }
        if (request.items.size > WatchlistRules.MAX_ITEMS) {
            throw ValidationException("Watchlist cannot contain more than ${WatchlistRules.MAX_ITEMS} items")
        }

        val deduped = LinkedHashMap<String, Long>()
        request.items.forEach { item ->
            if (!WatchlistRules.isValidQuoteId(item.quoteId)) {
                throw ValidationException("Invalid quote id")
            }
            val followedAt = normalizeFollowedAt(item.followedAt, nowMillis)
            val existing = deduped[item.quoteId]
            deduped[item.quoteId] = if (existing == null) followedAt else maxOf(existing, followedAt)
        }

        return deduped.map { (quoteId, followedAt) ->
            WatchlistItemDto(quoteId = quoteId, followedAt = followedAt)
        }
    }

    fun normalizeFollowedAt(
        followedAt: Long,
        nowMillis: Long,
    ): Long =
        when {
            followedAt < 0 -> {
                throw ValidationException("Followed time must not be negative")
            }

            followedAt == 0L -> {
                0L
            }

            followedAt < WatchlistRules.MIN_FOLLOWED_AT_MILLIS -> {
                0L
            }

            followedAt > nowMillis + WatchlistRules.MAX_FOLLOWED_AT_FUTURE_SKEW_MILLIS -> {
                throw ValidationException("Followed time is too far in the future")
            }

            else -> {
                followedAt
            }
        }
}
