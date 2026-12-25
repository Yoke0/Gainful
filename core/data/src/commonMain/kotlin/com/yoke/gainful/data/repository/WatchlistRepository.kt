package com.yoke.gainful.data.repository

import com.yoke.gainful.model.WatchlistAddResult
import com.yoke.gainful.model.WatchlistEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface WatchlistRepository {
    val entries: Flow<List<WatchlistEntry>>

    val quoteIds: Flow<List<String>>
        get() = entries.map { entries -> entries.map { it.quoteId } }

    suspend fun add(quoteId: String): WatchlistAddResult

    suspend fun remove(quoteId: String)

    /** Reorders existing entries without adding or removing watchlist membership. */
    suspend fun setOrder(quoteIds: List<String>)
}
