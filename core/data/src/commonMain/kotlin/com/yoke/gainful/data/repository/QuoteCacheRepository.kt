package com.yoke.gainful.data.repository

import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

interface QuoteCacheRepository {
    suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshot>

    fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshot>>

    suspend fun upsert(snapshot: QuoteSnapshot)

    /** Updates only the quote, preserving current trends and ignoring newer cached snapshots. */
    suspend fun upsertQuote(quoteId: String, quote: StockQuote, requestedAt: Long) {
        val current =
            try {
                getByQuoteIds(listOf(quoteId)).firstOrNull()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                null
            }
        if (current != null && current.lastUpdated > requestedAt) return
        upsert(
            QuoteSnapshot(
                quoteId = quoteId,
                code = quote.code,
                name = quote.name,
                quote = quote,
                trends = current?.trends.orEmpty(),
                lastUpdated = requestedAt,
            ),
        )
    }

    /** Updates only the quote for a batch, preserving trends and ignoring newer cached snapshots. */
    suspend fun upsertQuotes(quotes: List<StockQuote>, requestedAt: Long) {
        quotes.forEach { quote -> upsertQuote(quote.quoteId, quote, requestedAt) }
    }

    /** Replaces only the trend series, preserving the current quote and its freshness timestamp. */
    suspend fun updateTrends(quoteId: String, trends: List<StockTrend>) {
        val current = getByQuoteIds(listOf(quoteId)).firstOrNull() ?: return
        upsert(current.copy(trends = trends))
    }

    suspend fun upsertAll(snapshots: List<QuoteSnapshot>)
}
