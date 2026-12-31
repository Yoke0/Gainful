package com.yoke.gainful.database.model

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID

@Entity(
    tableName = "pnl_cache",
    primaryKeys = ["account_id", "date"],
)
data class PnlCacheEntity(
    @ColumnInfo(name = "account_id") val accountId: String = LEGACY_ACCOUNT_ID,
    val date: String,
    val pnl: Double,
    @ColumnInfo(name = "last_updated") val lastUpdated: Long,
)
