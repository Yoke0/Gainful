package com.yoke.gainful.model

/**
 * Three-way merge for the ordered watchlist.
 *
 * Membership is a set merge where a removal on either side wins. Ordering prefers the side that
 * actually reordered; a first sync (empty base) prefers the local order. Follow times take the
 * larger value, treating 0 as unknown.
 */
fun mergeWatchlist(
    base: List<WatchlistEntry>,
    local: List<WatchlistEntry>,
    server: List<WatchlistEntry>,
): List<WatchlistEntry> {
    val baseIds = base.map { it.quoteId }.distinct()
    val localIds = local.map { it.quoteId }.distinct()
    val serverIds = server.map { it.quoteId }.distinct()

    val baseSet = baseIds.toSet()
    val localSet = localIds.toSet()
    val serverSet = serverIds.toSet()

    // A removal on either side wins; additions from both sides survive.
    val removed = (baseSet - localSet) + (baseSet - serverSet)
    val resultSet = (localSet + serverSet) - removed

    val localCanonical = baseIds.filter { it in localSet } + localIds.filter { it !in baseSet }
    val serverCanonical = baseIds.filter { it in serverSet } + serverIds.filter { it !in baseSet }
    val localReordered =
        (baseIds.isEmpty() && localIds.isNotEmpty()) || localIds != localCanonical
    val serverReordered = serverIds != serverCanonical

    val primaryIds =
        when {
            localReordered -> localIds
            serverReordered -> serverIds
            else -> baseIds
        }
    val secondaryIds =
        when {
            localReordered -> serverIds
            serverReordered -> localIds
            else -> serverIds + localIds
        }

    val ordered = primaryIds.filter { it in resultSet }.distinct()
    val resultIds =
        (ordered + secondaryIds.filter { it in resultSet && it !in ordered }).distinct()

    val localTimes = local.groupBy { it.quoteId }.mapValues { (_, entries) -> entries.maxOf { it.followedAt } }
    val serverTimes = server.groupBy { it.quoteId }.mapValues { (_, entries) -> entries.maxOf { it.followedAt } }
    return resultIds.map { quoteId ->
        WatchlistEntry(
            quoteId = quoteId,
            followedAt = maxOf(localTimes[quoteId] ?: 0L, serverTimes[quoteId] ?: 0L),
        )
    }
}
