package com.yoke.gainful.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.yoke.gainful.database.model.KLineCacheMetaEntity

@Dao
interface KLineCacheMetaDao {
    @Query(
        "SELECT full_history FROM kline_cache_meta WHERE asset_id = :assetId AND fq_type = :fqType AND period = :period",
    )
    suspend fun isFullHistoryLoaded(
        assetId: String,
        fqType: Int,
        period: Int,
    ): Boolean?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: KLineCacheMetaEntity)
}
