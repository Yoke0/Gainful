package com.yoke.gainful.database.model

import androidx.room3.ColumnInfo
import androidx.room3.Entity

/**
 * Tracks successful initial provider-available history fetches per asset, adjustment type and
 * K-line period, so later raw-price requests can fetch only the incremental tail.
 */
@Entity(
    tableName = "kline_cache_meta",
    primaryKeys = ["asset_id", "fq_type", "period"],
)
data class KLineCacheMetaEntity(
    @ColumnInfo(name = "asset_id") val assetId: String,
    @ColumnInfo(name = "fq_type") val fqType: Int,
    val period: Int,
    @ColumnInfo(name = "full_history") val fullHistory: Boolean,
    @ColumnInfo(name = "last_updated") val lastUpdated: Long,
)
