package com.yoke.gainful.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Temporary pre-migration copy of local transactions. The table is replaced atomically before the
 * local transactions are cleared and is deleted once the full pull succeeds.
 */
@Entity(tableName = "transaction_migration_backup")
data class TransactionMigrationBackupEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "asset_id") val assetId: String,
    val type: Int,
    val quantity: Double = 0.0,
    val price: Double = 0.0,
    val amount: Double = 0.0,
    @ColumnInfo(name = "trade_date") val tradeDate: Long,
    val timestamp: Long,
    @ColumnInfo(name = "updated_at", defaultValue = "0") val updatedAt: Long,
)
