package com.yoke.gainful.sync

import com.yoke.gainful.common.Logger
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.domain.usecase.holding.GetHoldingsDisplayUseCase
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.domain.usecase.quote.GetQuoteUniverseUseCase
import com.yoke.gainful.widget.domain.GetTodayPnlUseCase
import com.yoke.gainful.widget.syncWidgetData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class StockPriceFetchService(
    private val quoteUniverse: GetQuoteUniverseUseCase,
    private val ensureQuotes: EnsureQuotesUseCase,
    private val assetRepository: AssetRepository,
    private val quoteCacheRepository: QuoteCacheRepository,
    private val transactionRepository: TransactionRepository,
    private val appSettingsRepository: AppSettingsRepository,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val refreshMutex = Mutex()
    private var lastTrendRefreshAt: Long? = null

    /**
     * Refreshes the active quote universe. Set [force] for an explicit user refresh: it bypasses
     * the freshness grace and refreshes trends as well as quotes.
     */
    suspend fun fetchAllHoldings(force: Boolean = false) {
        if (!refreshMutex.tryLock()) {
            // Join the refresh that is already running instead of issuing a duplicate batch.
            refreshMutex.withLock { }
            return
        }
        try {
            fetchAllHoldingsInternal(force)
        } finally {
            refreshMutex.unlock()
        }
    }

    private suspend fun fetchAllHoldingsInternal(force: Boolean) {
        val quoteIds =
            try {
                quoteUniverse()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                return
            }
        if (quoteIds.isEmpty()) return

        val currentTime = now()
        val refreshTrends =
            force ||
                (
                    lastTrendRefreshAt?.let { previous ->
                        currentTime - previous >= TREND_REFRESH_INTERVAL.inWholeMilliseconds
                    } ?: false
                )

        ensureQuotes(
            quoteIds,
            force = true,
            refreshTrends = refreshTrends,
            maxQuoteAgeMillis = if (force) null else QUOTE_REFRESH_GRACE.inWholeMilliseconds,
        )
        if (lastTrendRefreshAt == null || refreshTrends) {
            lastTrendRefreshAt = currentTime
        }
        recordQuoteRefresh()
        syncWidgetDataIfNeeded()
    }

    private suspend fun recordQuoteRefresh() {
        try {
            appSettingsRepository.setLastQuoteRefreshAt(now())
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            // The countdown timestamp is best-effort; a storage failure must not fail the refresh.
        }
    }

    private suspend fun syncWidgetDataIfNeeded() {
        try {
            val holdingsUseCase =
                GetHoldingsDisplayUseCase(
                    transactionRepository = transactionRepository,
                    assetRepository = assetRepository,
                    quoteCacheRepository = quoteCacheRepository,
                    ensureQuotes = ensureQuotes,
                )
            val useCase = GetTodayPnlUseCase(holdingsUseCase)
            val pnl = useCase.compute(title = "", noDataText = "")
            syncWidgetData(pnl)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Throwable) {
            Logger.warn(TAG, "Widget data sync failed: ${exception.message}")
        }
    }

    companion object {
        internal val TREND_REFRESH_INTERVAL = 9.minutes
        internal val QUOTE_REFRESH_GRACE = 5.seconds
        private const val TAG = "StockPriceFetch"
    }
}
