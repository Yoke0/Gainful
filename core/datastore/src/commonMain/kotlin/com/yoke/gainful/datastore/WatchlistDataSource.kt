package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.model.WatchlistAddResult
import com.yoke.gainful.model.WatchlistEntry
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.WatchlistFollowTimeProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

class WatchlistDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    val quoteIds: Flow<List<String>> =
        dataStore.data.map { data ->
            data.watchlist?.quote_ids?.toList().orEmpty()
        }

    val entries: Flow<List<WatchlistEntry>> =
        dataStore.data.map { data ->
            data.watchlist?.toEntries().orEmpty()
        }

    suspend fun add(
        quoteId: String,
        maxItems: Int = Int.MAX_VALUE,
    ): WatchlistAddResult {
        if (quoteId.isBlank()) return WatchlistAddResult.AlreadyPresent
        val followedAt = now()
        var result = WatchlistAddResult.AlreadyPresent
        dataStore.updateData { data ->
            val watchlist = data.watchlist ?: WatchlistProto()
            when {
                quoteId in watchlist.quote_ids -> {
                    result = WatchlistAddResult.AlreadyPresent
                    data
                }

                watchlist.quote_ids.size >= maxItems -> {
                    result = WatchlistAddResult.LimitReached
                    data
                }

                else -> {
                    result = WatchlistAddResult.Added
                    data.copy(
                        watchlist =
                            watchlist.copy(
                                quote_ids = watchlist.quote_ids + quoteId,
                                followed_at =
                                    watchlist.followed_at.filterNot { it.quote_id == quoteId } +
                                        WatchlistFollowTimeProto(quote_id = quoteId, followed_at = followedAt),
                            ),
                    )
                }
            }
        }
        return result
    }

    suspend fun remove(quoteId: String) {
        dataStore.updateData { data ->
            val watchlist = data.watchlist ?: WatchlistProto()
            if (quoteId !in watchlist.quote_ids) {
                data
            } else {
                data.copy(
                    watchlist =
                        watchlist.copy(
                            quote_ids = watchlist.quote_ids - quoteId,
                            followed_at = watchlist.followed_at.filterNot { it.quote_id == quoteId },
                        ),
                )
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

private fun WatchlistProto.toEntries(): List<WatchlistEntry> {
    val times = followed_at.associate { it.quote_id to it.followed_at }
    return quote_ids.map { quoteId ->
        WatchlistEntry(quoteId = quoteId, followedAt = times[quoteId] ?: 0L)
    }
}
