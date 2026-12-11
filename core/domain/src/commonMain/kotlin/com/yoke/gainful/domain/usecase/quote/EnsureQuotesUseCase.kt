package com.yoke.gainful.domain.usecase.quote

import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.model.QuoteSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/**
 * Makes sure every requested quote is available in the local quote cache.
 *
 * Cached ids with intraday trends are skipped unless [force] is true; missing, quote-only or forced
 * ids are fetched in parallel (quote + intraday trends) and persisted as [QuoteSnapshot]s so the UI
 * can observe them reactively.
 *
 * @return the number of quotes that were fetched and written successfully.
 */
class EnsureQuotesUseCase(
    private val marketRepository: MarketRepository,
    private val quoteCacheRepository: QuoteCacheRepository,
) {
    private val refreshMutex = Mutex()

    suspend operator fun invoke(
        quoteIds: List<String>,
        force: Boolean = false,
    ): Int {
        val requestedIds = quoteIds.filter { it.isNotBlank() }.distinct()
        if (requestedIds.isEmpty()) return 0

        // Serialize batches on the shared instance so a slow initial load cannot
        // overwrite a later forced refresh. IDs within a batch still load in parallel.
        return refreshMutex.withLock {
            val cachedIds =
                if (force) {
                    emptySet()
                } else {
                    quoteCacheRepository.getByQuoteIds(requestedIds)
                        .filter { it.trends.isNotEmpty() }
                        .map { it.quoteId }
                        .toSet()
                }
            val missingIds = requestedIds.filterNot { it in cachedIds }
            if (missingIds.isEmpty()) return@withLock 0

            val results =
                coroutineScope {
                    missingIds.map { quoteId -> async { fetchAndCache(quoteId) } }.awaitAll()
                }
            results.count { it }
        }
    }

    private suspend fun fetchAndCache(quoteId: String): Boolean {
        return try {
            val requestedAt = Clock.System.now().toEpochMilliseconds()
            val quote = marketRepository.getQuote(quoteId) ?: return false
            val trends =
                try {
                    marketRepository.getTrends(quoteId)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // Intraday charts are optional; a failed trends request must not
                    // discard a successfully fetched price.
                    emptyList()
                }
            quoteCacheRepository.upsert(
                QuoteSnapshot(
                    quoteId = quoteId,
                    code = quote.code,
                    name = quote.name,
                    quote = quote,
                    trends = trends,
                    lastUpdated = requestedAt,
                ),
            )
            true
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            // Isolate a failed quote so the remaining entries can still be cached.
            false
        }
    }
}
