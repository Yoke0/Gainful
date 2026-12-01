package com.yoke.gainful.domain.usecase.quote

import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.model.QuoteSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.time.Clock

/**
 * Makes sure every requested quote is available in the local quote cache.
 *
 * Cached ids are skipped; missing ones are fetched in parallel (quote + intraday trends)
 * and persisted as [QuoteSnapshot]s so the UI can observe them reactively.
 */
class EnsureQuotesUseCase(
    private val marketRepository: MarketRepository,
    private val quoteCacheRepository: QuoteCacheRepository,
) {
    suspend operator fun invoke(quoteIds: List<String>) {
        val requestedIds = quoteIds.filter { it.isNotBlank() }.distinct()
        if (requestedIds.isEmpty()) return

        val cachedIds = quoteCacheRepository.getByQuoteIds(requestedIds).map { it.quoteId }.toSet()
        val missingIds = requestedIds.filterNot { it in cachedIds }
        if (missingIds.isEmpty()) return

        coroutineScope {
            missingIds.map { quoteId -> async { fetchAndCache(quoteId) } }.awaitAll()
        }
    }

    private suspend fun fetchAndCache(quoteId: String) {
        try {
            val quote = marketRepository.getQuote(quoteId) ?: return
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
                    lastUpdated = Clock.System.now().toEpochMilliseconds(),
                ),
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            // Isolate a failed quote so the remaining entries can still be cached.
        }
    }
}
