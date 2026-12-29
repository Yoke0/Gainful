package com.yoke.gainful.data.repository

/**
 * Narrow port for local write paths that need to wake the sync scheduler without depending on
 * the sync implementation module.
 */
interface SyncRequestSink {
    fun requestTransactions()

    fun requestWatchlist()

    fun requestOutbox()
}

object NoOpSyncRequestSink : SyncRequestSink {
    override fun requestTransactions() = Unit

    override fun requestWatchlist() = Unit

    override fun requestOutbox() = Unit
}
