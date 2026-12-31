package com.yoke.gainful.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import com.yoke.gainful.database.model.KLineCacheEntity

@Dao
interface KLineCacheDao {
    @Query(
        "SELECT * FROM kline_cache WHERE asset_id = :assetId AND fq_type = :fqType AND period = :period ORDER BY date ASC",
    )
    suspend fun getByAssetIdAndPeriod(
        assetId: String,
        fqType: Int,
        period: Int,
    ): List<KLineCacheEntity>

    @Query(
        "SELECT * FROM kline_cache WHERE asset_id = :assetId AND fq_type = :fqType AND period = :period AND date = :date",
    )
    suspend fun getByAssetIdAndDate(
        assetId: String,
        fqType: Int,
        period: Int,
        date: String,
    ): KLineCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<KLineCacheEntity>)

    @Query(
        "DELETE FROM kline_cache WHERE asset_id = :assetId AND fq_type = :fqType AND period = :period AND date >= :startDate",
    )
    suspend fun deleteFromDate(
        assetId: String,
        fqType: Int,
        period: Int,
        startDate: String,
    )

    @Transaction
    suspend fun replaceFromDate(
        assetId: String,
        fqType: Int,
        period: Int,
        startDate: String,
        entities: List<KLineCacheEntity>,
    ) {
        deleteFromDate(assetId, fqType, period, startDate)
        insertAll(entities)
    }

    @Query("DELETE FROM kline_cache WHERE asset_id = :assetId")
    suspend fun deleteBarsByAssetId(assetId: String)

    @Query("DELETE FROM kline_cache_meta WHERE asset_id = :assetId")
    suspend fun deleteMetadataByAssetId(assetId: String)

    @Transaction
    suspend fun deleteByAssetId(assetId: String) {
        deleteBarsByAssetId(assetId)
        deleteMetadataByAssetId(assetId)
    }

    @Query("DELETE FROM kline_cache WHERE last_updated < :timestamp")
    suspend fun deleteOlderThan(timestamp: Long)
}
