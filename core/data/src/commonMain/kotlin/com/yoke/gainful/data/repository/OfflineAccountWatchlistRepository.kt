package com.yoke.gainful.data.repository

import com.yoke.gainful.datastore.AccountWatchlistDataSource
import kotlinx.coroutines.flow.Flow

class OfflineAccountWatchlistRepository(
    private val dataSource: AccountWatchlistDataSource,
) : WatchlistRepository {
    override val quoteIds: Flow<List<String>> = dataSource.quoteIds

    override suspend fun add(quoteId: String) {
        dataSource.add(quoteId)
    }

    override suspend fun remove(quoteId: String) {
        dataSource.remove(quoteId)
    }

    override suspend fun setOrder(quoteIds: List<String>) {
        dataSource.setOrder(quoteIds)
    }
}
