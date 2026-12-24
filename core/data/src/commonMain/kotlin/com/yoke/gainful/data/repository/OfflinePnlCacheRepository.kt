package com.yoke.gainful.data.repository

import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.dao.PnlCacheDao
import com.yoke.gainful.database.model.PnlCacheEntity
import kotlin.time.Clock

class OfflinePnlCacheRepository(
    private val dao: PnlCacheDao,
    private val accountId: String = LEGACY_ACCOUNT_ID,
) : PnlCacheRepository {
    override suspend fun getDailyPnl(startDate: String, endDate: String): Map<String, Double> {
        return dao.getByDateRange(startDate, endDate, accountId).associate { it.date to it.pnl }
    }

    override suspend fun saveDailyPnl(dailyPnl: Map<String, Double>) {
        val now = Clock.System.now().toEpochMilliseconds()
        dao.replaceAll(
            dailyPnl.map { (date, pnl) ->
                PnlCacheEntity(
                    accountId = accountId,
                    date = date,
                    pnl = pnl,
                    lastUpdated = now,
                )
            },
            accountId = accountId,
        )
    }

    override suspend fun clear() {
        dao.deleteAll(accountId)
    }
}
