package com.yoke.gainful.data.repository

import kotlinx.coroutines.flow.Flow

interface WatchlistRepository {
    val quoteIds: Flow<List<String>>

    suspend fun add(quoteId: String)

    suspend fun remove(quoteId: String)

    /** Reorders existing entries without adding or removing watchlist membership. */
    suspend fun setOrder(quoteIds: List<String>)
}
