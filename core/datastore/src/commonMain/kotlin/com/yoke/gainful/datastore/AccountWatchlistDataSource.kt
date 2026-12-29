package com.yoke.gainful.datastore

import com.yoke.gainful.model.WatchlistAddResult
import com.yoke.gainful.model.WatchlistEntry
import com.yoke.gainful.model.WatchlistSyncState
import com.yoke.gainful.model.mergeWatchlist
import com.yoke.gainful.proto.AccountDataProto
import com.yoke.gainful.proto.WatchlistFollowTimeProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

class AccountWatchlistDataSource(
    private val accountDataStore: AccountDataStore,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    val quoteIds: Flow<List<String>> =
        accountDataStore.data.map { data ->
            data.watchlist?.quote_ids?.toList().orEmpty()
        }

    val entries: Flow<List<WatchlistEntry>> =
        accountDataStore.data.map { data -> data.toLocalEntries() }

    val syncState: Flow<WatchlistSyncState> =
        accountDataStore.data.map { data -> data.toSyncState() }

    suspend fun readSyncState(): WatchlistSyncState = syncState.first()

    suspend fun add(
        quoteId: String,
        maxItems: Int = Int.MAX_VALUE,
    ): WatchlistAddResult {
        if (quoteId.isBlank()) return WatchlistAddResult.AlreadyPresent
        val followedAt = now()
        var result = WatchlistAddResult.AlreadyPresent
        accountDataStore.update { data ->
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
        accountDataStore.update { data ->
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

    suspend fun applyServerSnapshot(
        serverItems: List<WatchlistEntry>,
        serverVersion: Long,
        syncedAt: Long,
    ) {
        val current = accountDataStore.data.first().watchlist ?: WatchlistProto()
        val currentLocal = current.toLocalEntries()
        val currentBase = current.toBaseEntries()
        val mergedNow = mergeWatchlist(base = currentBase, local = currentLocal, server = serverItems)
        if (
            current.synced_version == serverVersion &&
            currentBase == serverItems &&
            currentLocal == mergedNow
        ) {
            // Avoid rewriting the full list for unchanged snapshots. The timestamp is still
            // updated so the scheduler's freshness check reflects the successful check.
            if (current.last_synced_at != syncedAt) {
                accountDataStore.update { data ->
                    val watchlist = data.watchlist ?: WatchlistProto()
                    data.copy(watchlist = watchlist.copy(last_synced_at = syncedAt))
                }
            }
            return
        }
        accountDataStore.update { data ->
            val watchlist = data.watchlist ?: WatchlistProto()
            val merged =
                mergeWatchlist(
                    base = watchlist.toBaseEntries(),
                    local = watchlist.toLocalEntries(),
                    server = serverItems,
                )
            data.copy(
                watchlist =
                    watchlist.copy(
                        quote_ids = merged.map { it.quoteId },
                        synced_quote_ids = serverItems.map { it.quoteId },
                        synced_version = serverVersion,
                        last_synced_at = syncedAt,
                        followed_at =
                            merged.map {
                                WatchlistFollowTimeProto(quote_id = it.quoteId, followed_at = it.followedAt)
                            },
                        synced_followed_at =
                            serverItems.map {
                                WatchlistFollowTimeProto(quote_id = it.quoteId, followed_at = it.followedAt)
                            },
                    ),
            )
        }
    }

    suspend fun setLastSyncedAt(time: Long) {
        accountDataStore.update { data ->
            val watchlist = data.watchlist ?: WatchlistProto()
            data.copy(watchlist = watchlist.copy(last_synced_at = time))
        }
    }

    suspend fun clearSyncState() {
        accountDataStore.update { data ->
            val watchlist = data.watchlist ?: WatchlistProto()
            data.copy(
                watchlist =
                    watchlist.copy(
                        synced_quote_ids = emptyList(),
                        synced_version = 0L,
                        last_synced_at = 0L,
                        synced_followed_at = emptyList(),
                    ),
            )
        }
    }
}

private fun AccountDataProto.toLocalEntries(): List<WatchlistEntry> {
    val watchlist = this.watchlist ?: return emptyList()
    val times = watchlist.followed_at.associate { it.quote_id to it.followed_at }
    return watchlist.quote_ids.map { quoteId ->
        WatchlistEntry(quoteId = quoteId, followedAt = times[quoteId] ?: 0L)
    }
}

private fun WatchlistProto.toLocalEntries(): List<WatchlistEntry> {
    val times = followed_at.associate { it.quote_id to it.followed_at }
    return quote_ids.map { quoteId ->
        WatchlistEntry(quoteId = quoteId, followedAt = times[quoteId] ?: 0L)
    }
}

private fun WatchlistProto.toBaseEntries(): List<WatchlistEntry> {
    val times = synced_followed_at.associate { it.quote_id to it.followed_at }
    return synced_quote_ids.map { quoteId ->
        WatchlistEntry(quoteId = quoteId, followedAt = times[quoteId] ?: 0L)
    }
}

private fun AccountDataProto.toSyncState(): WatchlistSyncState {
    val watchlist = this.watchlist ?: WatchlistProto()
    return WatchlistSyncState(
        localQuoteIds = watchlist.quote_ids.toList(),
        localFollowedAt = watchlist.followed_at.associate { it.quote_id to it.followed_at },
        baseQuoteIds = watchlist.synced_quote_ids.toList(),
        baseFollowedAt = watchlist.synced_followed_at.associate { it.quote_id to it.followed_at },
        baseVersion = watchlist.synced_version,
        lastSyncedAt = watchlist.last_synced_at,
    )
}
