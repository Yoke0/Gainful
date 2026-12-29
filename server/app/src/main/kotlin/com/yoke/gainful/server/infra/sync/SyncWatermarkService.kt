package com.yoke.gainful.server.infra.sync

import com.yoke.gainful.server.feature.transactions.TransactionService
import com.yoke.gainful.server.feature.watchlist.WatchlistService
import com.yoke.gainful.server.sync.SyncWatermark
import com.yoke.gainful.server.sync.SyncWatermarkProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.uuid.Uuid

class SyncWatermarkService(
    private val transactionService: TransactionService,
    private val watchlistService: WatchlistService,
) : SyncWatermarkProvider {
    override suspend fun current(userId: Uuid): SyncWatermark =
        withContext(Dispatchers.IO) {
            SyncWatermark(
                transactionCursor = transactionService.latestCursor(userId),
                watchlistVersion = watchlistService.currentVersion(userId),
            )
        }
}
