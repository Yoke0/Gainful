package com.yoke.gainful.datastore

import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AccountWatchlistDataSource(
    private val accountDataStore: AccountDataStore,
) {
    val quoteIds: Flow<List<String>> =
        accountDataStore.data.map { data ->
            data.watchlist?.quote_ids?.toList().orEmpty()
        }

    suspend fun add(quoteId: String) {
        if (quoteId.isBlank()) return
        accountDataStore.update { data ->
            val watchlist = data.watchlist ?: WatchlistProto()
            if (quoteId in watchlist.quote_ids) {
                data
            } else {
                data.copy(watchlist = watchlist.copy(quote_ids = watchlist.quote_ids + quoteId))
            }
        }
    }

    suspend fun remove(quoteId: String) {
        accountDataStore.update { data ->
            val watchlist = data.watchlist ?: WatchlistProto()
            if (quoteId !in watchlist.quote_ids) {
                data
            } else {
                data.copy(watchlist = watchlist.copy(quote_ids = watchlist.quote_ids - quoteId))
            }
        }
    }

    suspend fun clear() {
        accountDataStore.update { data ->
            data.copy(watchlist = WatchlistProto())
        }
    }

    suspend fun setOrder(quoteIds: List<String>) {
        accountDataStore.update { data ->
            val watchlist = data.watchlist ?: return@update data
            val currentIds = watchlist.quote_ids
            val currentIdSet = currentIds.toSet()
            val requestedIds = quoteIds.distinct().filter { it in currentIdSet }
            val requestedIdSet = requestedIds.toSet()
            // Reordering must not change membership: a stale or filtered UI snapshot
            // must neither remove newly added entries nor restore removed entries.
            val orderedIds = requestedIds + currentIds.filterNot { it in requestedIdSet }
            data.copy(watchlist = watchlist.copy(quote_ids = orderedIds))
        }
    }
}
