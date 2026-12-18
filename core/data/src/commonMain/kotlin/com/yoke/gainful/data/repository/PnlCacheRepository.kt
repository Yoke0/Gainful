package com.yoke.gainful.data.repository

interface PnlCacheRepository {
    suspend fun getDailyPnl(startDate: String, endDate: String): Map<String, Double>

    /** Replaces the whole cache with [dailyPnl]; an empty map clears it. */
    suspend fun saveDailyPnl(dailyPnl: Map<String, Double>)

    suspend fun clear()
}
