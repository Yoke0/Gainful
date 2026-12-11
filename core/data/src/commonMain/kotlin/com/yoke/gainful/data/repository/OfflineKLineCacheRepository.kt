package com.yoke.gainful.data.repository

import com.yoke.gainful.database.dao.KLineCacheDao
import com.yoke.gainful.database.dao.KLineCacheMetaDao
import com.yoke.gainful.database.model.KLineCacheEntity
import com.yoke.gainful.database.model.KLineCacheMetaEntity
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import kotlin.time.Clock

class OfflineKLineCacheRepository(
    private val dao: KLineCacheDao,
    private val metaDao: KLineCacheMetaDao,
) : KLineCacheRepository {
    override suspend fun getByAssetId(
        assetId: String,
        period: KLinePeriod,
        fqType: FqType,
    ): List<KLine> {
        return dao.getByAssetIdAndPeriod(assetId, fqType.value, period.value).map { it.toDomain() }
    }

    override suspend fun getByAssetIdAndDate(
        assetId: String,
        date: String,
        period: KLinePeriod,
        fqType: FqType,
    ): KLine? {
        return dao.getByAssetIdAndDate(assetId, fqType.value, period.value, date)?.toDomain()
    }

    override suspend fun insertAll(
        assetId: String,
        klines: List<KLine>,
        period: KLinePeriod,
        fqType: FqType,
    ) {
        val now = Clock.System.now().toEpochMilliseconds()
        dao.insertAll(klines.map { it.toEntity(assetId, period, fqType, now) })
    }

    override suspend fun replaceFromDate(
        assetId: String,
        startDate: String,
        klines: List<KLine>,
        period: KLinePeriod,
        fqType: FqType,
    ) {
        val now = Clock.System.now().toEpochMilliseconds()
        dao.replaceFromDate(
            assetId = assetId,
            fqType = fqType.value,
            period = period.value,
            startDate = startDate,
            entities = klines.map { it.toEntity(assetId, period, fqType, now) },
        )
    }

    override suspend fun deleteByAssetId(assetId: String) {
        dao.deleteByAssetId(assetId)
    }

    override suspend fun isFullHistoryLoaded(
        assetId: String,
        period: KLinePeriod,
        fqType: FqType,
    ): Boolean = metaDao.isFullHistoryLoaded(assetId, fqType.value, period.value) ?: false

    override suspend fun markFullHistoryLoaded(
        assetId: String,
        period: KLinePeriod,
        fqType: FqType,
    ) {
        metaDao.upsert(
            KLineCacheMetaEntity(
                assetId = assetId,
                fqType = fqType.value,
                period = period.value,
                fullHistory = true,
                lastUpdated = Clock.System.now().toEpochMilliseconds(),
            ),
        )
    }

    private fun KLineCacheEntity.toDomain(): KLine {
        return KLine(
            date = date,
            open = open,
            close = close,
            high = high,
            low = low,
            volume = volume,
            turnover = turnover,
            amplitude = amplitude,
            changePercent = changePercent,
            changeAmount = changeAmount,
            turnoverRate = turnoverRate,
        )
    }

    private fun KLine.toEntity(
        assetId: String,
        period: KLinePeriod,
        fqType: FqType,
        lastUpdated: Long,
    ): KLineCacheEntity {
        return KLineCacheEntity(
            assetId = assetId,
            fqType = fqType.value,
            period = period.value,
            date = date,
            open = open,
            close = close,
            high = high,
            low = low,
            volume = volume,
            turnover = turnover,
            amplitude = amplitude,
            changePercent = changePercent,
            changeAmount = changeAmount,
            turnoverRate = turnoverRate,
            lastUpdated = lastUpdated,
        )
    }
}
