package com.yoke.gainful.database.model

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID

/**
 * Temporary pre-migration copy of local transactions. The table is replaced atomically before the
 * local transactions are cleared and is deleted once the full pull succeeds.
 */
@Entity(
    tableName = "transaction_migration_backup",
    primaryKeys = ["account_id", "id"],
)
data class TransactionMigrationBackupEntity(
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
