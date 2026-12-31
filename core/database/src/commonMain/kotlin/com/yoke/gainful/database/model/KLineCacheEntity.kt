package com.yoke.gainful.database.model

import androidx.room3.ColumnInfo
import androidx.room3.Entity

@Entity(
    tableName = "kline_cache",
    primaryKeys = ["asset_id", "fq_type", "period", "date"],
)
data class KLineCacheEntity(
    @ColumnInfo(name = "asset_id") val assetId: String,
    @ColumnInfo(name = "fq_type") val fqType: Int,
    val period: Int,
    val date: String,
    val open: Double,
    val close: Double,
    val high: Double,
    val low: Double,
    val volume: Long,
    val turnover: Double,
    val amplitude: Double,
    @ColumnInfo(name = "change_percent") val changePercent: Double,
    @ColumnInfo(name = "change_amount") val changeAmount: Double,
    @ColumnInfo(name = "turnover_rate") val turnoverRate: Double,
    @ColumnInfo(name = "last_updated") val lastUpdated: Long,
)
