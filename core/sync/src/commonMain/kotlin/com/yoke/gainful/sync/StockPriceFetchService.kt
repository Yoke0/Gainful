package com.yoke.gainful.sync

import com.yoke.gainful.common.Logger
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.domain.usecase.holding.GetHoldingsDisplayUseCase
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.widget.domain.GetTodayPnlUseCase
import com.yoke.gainful.widget.syncWidgetData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

class StockPriceFetchService(
    private val assetRepository: AssetRepository,
    private val marketRepository: MarketRepository,
    private val quoteCacheRepository: QuoteCacheRepository,
    private val transactionRepository: TransactionRepository,
) {
    private val refreshMutex = Mutex()

    suspend fun fetchAllHoldings() {
        if (!refreshMutex.tryLock()) {
            // Join the refresh that is already running instead of issuing a duplicate batch.
            refreshMutex.withLock { }
            return
        }
        try {
            fetchAllHoldingsInternal()
        } finally {
            refreshMutex.unlock()
        }
    }

    private suspend fun fetchAllHoldingsInternal() {
        val assets = runCatching { assetRepository.getAssets().first() }.getOrNull() ?: return
        val holdings = assets.filter { it.quoteId.isNotBlank() }

        val snapshots =
            coroutineScope {
                holdings.map { asset ->
                    async { fetchSingleQuote(asset.quoteId) }
                }.mapNotNull { it.await() }
            }

        if (snapshots.isNotEmpty()) {
            quoteCacheRepository.upsertAll(snapshots)
            syncWidgetDataIfNeeded()
        }
    }

    private suspend fun syncWidgetDataIfNeeded() {
        try {
            val holdingsUseCase =
                GetHoldingsDisplayUseCase(
                    transactionRepository = transactionRepository,
                    assetRepository = assetRepository,
                    quoteCacheRepository = quoteCacheRepository,
                    ensureQuotes = EnsureQuotesUseCase(marketRepository, quoteCacheRepository),
                )
            val useCase = GetTodayPnlUseCase(holdingsUseCase)
            val pnl = useCase.compute(title = "", noDataText = "")
            syncWidgetData(pnl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Logger.warn(TAG, "Widget data sync failed: ${e.message}")
        }
    }

    private suspend fun fetchSingleQuote(quoteId: String): QuoteSnapshot? =
        runCatching {
            coroutineScope {
                val requestedAt = Clock.System.now().toEpochMilliseconds()
                val quote = marketRepository.getQuote(quoteId) ?: return@coroutineScope null
                val trends = marketRepository.getTrends(quoteId)
                QuoteSnapshot(
                    quoteId = quoteId,
                    code = quote.code,
                    name = quote.name,
                    quote = quote,
                    trends = trends,
                    lastUpdated = requestedAt,
                )
            }
        }.getOrNull()

    private companion object {
        const val TAG = "StockPriceFetch"
    }
}
