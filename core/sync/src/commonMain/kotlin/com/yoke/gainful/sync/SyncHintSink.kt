package com.yoke.gainful.sync

/** Push-side hints consumed by the sync scheduler. */
interface SyncHintSink {
    suspend fun onTransactionHint()

    suspend fun onWatchlistHint(version: Long?)

    suspend fun onHeartbeat(
        transactionCursor: String?,
        watchlistVersion: Long,
    )

    suspend fun onReconnected()
}
