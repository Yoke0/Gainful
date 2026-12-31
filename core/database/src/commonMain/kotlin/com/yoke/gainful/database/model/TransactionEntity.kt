package com.yoke.gainful.database.model

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID

@Entity(
    tableName = "transactions",
    primaryKeys = ["account_id", "id"],
    indices = [
        Index(value = ["account_id", "trade_date"]),
        Index(value = ["account_id", "asset_id"]),
        Index(value = ["account_id", "updated_at"]),
    ],
)
data class TransactionEntity(
    @ColumnInfo(name = "account_id") val accountId: String = LEGACY_ACCOUNT_ID,
    val id: String,
    @ColumnInfo(name = "asset_id") val assetId: String,
    val type: Int,
    val quantity: Double = 0.0,
    val price: Double = 0.0,
    val amount: Double = 0.0,
    @ColumnInfo(name = "trade_date") val tradeDate: Long,
    val timestamp: Long,
    @ColumnInfo(name = "updated_at", defaultValue = "0") val updatedAt: Long,
)
