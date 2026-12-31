package com.yoke.gainful.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.model.PnlCacheEntity

@Dao
interface PnlCacheDao {
    @Query(
        "SELECT * FROM pnl_cache WHERE account_id = :accountId " +
            "AND date BETWEEN :startDate AND :endDate ORDER BY date ASC",
    )
    suspend fun getByDateRange(
        startDate: String,
        endDate: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    ): List<PnlCacheEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM pnl_cache WHERE account_id = :accountId)")
    suspend fun hasAny(accountId: String = LEGACY_ACCOUNT_ID): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<PnlCacheEntity>)

    @Query("DELETE FROM pnl_cache WHERE account_id = :accountId")
    suspend fun deleteAll(accountId: String = LEGACY_ACCOUNT_ID)

    @Transaction
    suspend fun replaceAll(
        entities: List<PnlCacheEntity>,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) {
        deleteAll(accountId)
        if (entities.isNotEmpty()) {
            insertAll(entities)
        }
    }
}
