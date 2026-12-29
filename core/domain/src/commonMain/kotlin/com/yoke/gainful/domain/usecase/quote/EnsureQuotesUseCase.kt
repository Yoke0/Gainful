package com.yoke.gainful.domain.usecase.quote

import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlin.time.Clock

/**
 * Makes sure every requested quote is available in the local quote cache.
 *
 * This use case is the single coordinator for quote refreshes. Quotes are fetched in batches and
 * written before optional intraday trends, so a trends failure never discards a usable price.
 * Callers that request the same ids concurrently share the coordinator lock and re-check the cache
 * after waiting; forced refreshes still wait for any in-flight refresh and remain the final write.
 * A forced refresh may optionally reuse a snapshot updated within [maxQuoteAgeMillis], which lets
 * periodic refreshes join a page-triggered refresh instead of issuing a second batch.
 *
 * @return the number of quotes returned by the market provider and submitted for caching.
 */
class EnsureQuotesUseCase(
    private val marketRepository: MarketRepository,
    private val quoteCacheRepository: QuoteCacheRepository,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val refreshMutex = Mutex()

    suspend operator fun invoke(
        quoteIds: List<String>,
        force: Boolean = false,
        refreshTrends: Boolean = true,
        maxQuoteAgeMillis: Long? = null,
    ): Int {
        val requestedIds = quoteIds.filter { it.isNotBlank() }.distinct()
        if (requestedIds.isEmpty()) return 0
        val callTime = now()

        // Serialize refreshes on the shared instance so a slow initial load cannot overwrite a
        // later forced refresh and concurrent callers can reuse the cache written by the winner.
        return refreshMutex.withLock {
            val cached = quoteCacheRepository.getByQuoteIds(requestedIds)
            val cachedById = cached.associateBy { it.quoteId }
            val quoteIdsToFetch =
                requestedIds.filter { quoteId ->
                    val snapshot = cachedById[quoteId]
                    snapshot == null ||
                        (force && (maxQuoteAgeMillis == null || callTime - snapshot.lastUpdated > maxQuoteAgeMillis))
                }
            val writtenQuotes = fetchQuotes(quoteIdsToFetch)

            if (refreshTrends) {
                val snapshots =
                    if (quoteIdsToFetch.isNotEmpty()) {
                        try {
                            quoteCacheRepository.getByQuoteIds(requestedIds)
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (_: Exception) {
                            cached
                        }
                    } else {
                        cached
                    }
                val snapshotsById = snapshots.associateBy { it.quoteId }
                val trendIds =
                    requestedIds.filter { quoteId ->
                        val snapshot = snapshotsById[quoteId] ?: return@filter false
                        val refreshSnapshot =
                            force &&
                                (maxQuoteAgeMillis == null || callTime - snapshot.lastUpdated > maxQuoteAgeMillis)
                        refreshSnapshot || snapshot.trends.isEmpty()
                    }
                fetchTrends(trendIds)
            }
            writtenQuotes
        }
    }

    private suspend fun fetchQuotes(quoteIds: List<String>): Int {
        if (quoteIds.isEmpty()) return 0
        val requestedAt = now()
        var written = 0
        for (chunk in quoteIds.chunked(QUOTE_BATCH_SIZE)) {
            try {
                val requested = chunk.toSet()
                val quotes =
                    marketRepository.getBatchQuotes(chunk)
                        .filter { it.quoteId in requested }
                        .associateBy { it.quoteId }
                        .values
                        .toList()
                if (quotes.isEmpty()) continue
                quoteCacheRepository.upsertQuotes(quotes, requestedAt)
                written += quotes.size
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // Isolate a failed chunk so the remaining chunks can still be cached.
            }
        }
        return written
    }

    private suspend fun fetchTrends(quoteIds: List<String>) {
        if (quoteIds.isEmpty()) return
        val permits = Semaphore(MAX_CONCURRENT_TREND_REQUESTS)
        coroutineScope {
            quoteIds.map { quoteId ->
                async { permits.withPermit { fetchTrendAndCache(quoteId) } }
            }.awaitAll()
        }
    }

    private suspend fun fetchTrendAndCache(quoteId: String) {
        try {
            val trends = marketRepository.getTrends(quoteId)
            if (trends.isNotEmpty()) {
                quoteCacheRepository.updateTrends(quoteId, trends)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            // Intraday charts are optional; a failed trends request must not affect quotes.
        }
    }

    companion object {
        internal const val QUOTE_BATCH_SIZE = 50
        internal const val MAX_CONCURRENT_TREND_REQUESTS = 4
    }
}
