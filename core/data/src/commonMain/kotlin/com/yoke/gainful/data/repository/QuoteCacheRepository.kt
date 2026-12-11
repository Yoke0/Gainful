package com.yoke.gainful.data.repository

import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.StockQuote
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

    suspend fun upsertAll(snapshots: List<QuoteSnapshot>)
}
