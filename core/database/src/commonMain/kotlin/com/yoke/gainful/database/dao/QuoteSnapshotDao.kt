package com.yoke.gainful.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import com.yoke.gainful.database.model.QuoteSnapshotEntity
import com.yoke.gainful.model.StockTrend
import kotlinx.coroutines.flow.Flow

@Dao
interface QuoteSnapshotDao {
    @Query("SELECT * FROM quote_snapshots WHERE quote_id IN (:quoteIds)")
    suspend fun getByQuoteIds(quoteIds: List<String>): List<QuoteSnapshotEntity>

    @Query("SELECT * FROM quote_snapshots WHERE quote_id IN (:quoteIds)")
    fun getByQuoteIdsFlow(quoteIds: List<String>): Flow<List<QuoteSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: QuoteSnapshotEntity)

    @Transaction
    suspend fun upsert(snapshot: QuoteSnapshotEntity) {
        val current = getByQuoteIds(listOf(snapshot.quoteId)).firstOrNull()
        if (current != null && current.lastUpdated > snapshot.lastUpdated) return
        insertSnapshot(snapshot)
    }

    @Transaction
    suspend fun upsertQuote(snapshot: QuoteSnapshotEntity) {
        val current = getByQuoteIds(listOf(snapshot.quoteId)).firstOrNull()
        if (current != null && current.lastUpdated > snapshot.lastUpdated) return
        insertSnapshot(snapshot.copy(trendData = current?.trendData.orEmpty()))
    }

    @Transaction
    suspend fun updateTrends(quoteId: String, trends: List<StockTrend>) {
        val current = getByQuoteIds(listOf(quoteId)).firstOrNull() ?: return
        insertSnapshot(current.copy(trendData = trends))
    }

    @Transaction
    suspend fun upsertAll(snapshots: List<QuoteSnapshotEntity>) {
        snapshots.forEach { upsert(it) }
    }
}
