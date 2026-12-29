package com.yoke.gainful.api.rest

import kotlinx.serialization.Serializable

@Serializable
data class WatchlistItemDto(
    val quoteId: String,
    val followedAt: Long = 0L,
)

@Serializable
data class WatchlistResponse(
    val version: Long,
    val items: List<WatchlistItemDto>,
    val updatedAt: Long,
)

@Serializable
data class PutWatchlistRequest(
    val baseVersion: Long,
    val items: List<WatchlistItemDto>,
)
