package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.WatchlistRules
import com.yoke.gainful.datastore.WatchlistDataSource
import com.yoke.gainful.model.WatchlistEntry
import kotlinx.coroutines.flow.Flow

class OfflineWatchlistRepository(
    private val dataSource: WatchlistDataSource,
) : WatchlistRepository {
    override val entries: Flow<List<WatchlistEntry>> = dataSource.entries

    override suspend fun add(quoteId: String) = dataSource.add(quoteId, WatchlistRules.MAX_ITEMS)

    override suspend fun remove(quoteId: String) {
        dataSource.remove(quoteId)
    }

    override suspend fun setOrder(quoteIds: List<String>) {
        dataSource.setOrder(quoteIds)
    }
}
