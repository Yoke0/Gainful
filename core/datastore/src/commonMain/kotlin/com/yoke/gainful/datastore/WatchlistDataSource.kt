package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class WatchlistDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    val quoteIds: Flow<List<String>> =
        dataStore.data.map { data ->
            data.watchlist?.quote_ids?.toList().orEmpty()
        }

    suspend fun add(quoteId: String) {
        if (quoteId.isBlank()) return
        dataStore.updateData { data ->
            val watchlist = data.watchlist ?: WatchlistProto()
            if (quoteId in watchlist.quote_ids) {
                data
            } else {
                data.copy(watchlist = watchlist.copy(quote_ids = watchlist.quote_ids + quoteId))
            }
        }
    }

    suspend fun remove(quoteId: String) {
        dataStore.updateData { data ->
            val watchlist = data.watchlist ?: WatchlistProto()
            if (quoteId !in watchlist.quote_ids) {
                data
            } else {
                data.copy(watchlist = watchlist.copy(quote_ids = watchlist.quote_ids - quoteId))
            }
        }
    }

    suspend fun clear() {
        dataStore.updateData { data ->
            data.copy(watchlist = WatchlistProto())
        }
    }

    suspend fun setOrder(quoteIds: List<String>) {
        dataStore.updateData { data ->
            val watchlist = data.watchlist ?: return@updateData data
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
