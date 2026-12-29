package com.yoke.gainful.data.repository

import com.yoke.gainful.data.model.toDomain
import com.yoke.gainful.data.model.toEntity
import com.yoke.gainful.database.dao.QuoteSnapshotDao
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class OfflineQuoteCacheRepository(
    private val dao: QuoteSnapshotDao,
) : QuoteCacheRepository {
    override suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshot> {
        return dao.getByQuoteIds(quoteIds).map { it.toDomain() }
    }

    override fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshot>> {
        return dao.getByQuoteIdsFlow(quoteIds).map { entities -> entities.map { it.toDomain() } }
    }

    override suspend fun upsert(snapshot: QuoteSnapshot) {
        dao.upsert(snapshot.toEntity())
    }

    override suspend fun upsertQuote(quoteId: String, quote: StockQuote, requestedAt: Long) {
        dao.upsertQuote(
            QuoteSnapshot(
                quoteId = quoteId,
                code = quote.code,
                name = quote.name,
                quote = quote,
                trends = emptyList(),
                lastUpdated = requestedAt,
            ).toEntity(),
        )
    }

    override suspend fun upsertAll(snapshots: List<QuoteSnapshot>) {
        dao.upsertAll(snapshots.map { it.toEntity() })
    }

    override suspend fun updateTrends(quoteId: String, trends: List<StockTrend>) {
        dao.updateTrends(quoteId, trends)
    }
}
