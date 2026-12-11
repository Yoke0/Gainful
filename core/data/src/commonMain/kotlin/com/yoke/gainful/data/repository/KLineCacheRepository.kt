package com.yoke.gainful.data.repository

import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod

interface KLineCacheRepository {
    suspend fun getByAssetId(
        assetId: String,
        period: KLinePeriod = KLinePeriod.DAILY,
        fqType: FqType = FqType.QFQ,
    ): List<KLine>

    suspend fun getByAssetIdAndDate(
        assetId: String,
        date: String,
        period: KLinePeriod = KLinePeriod.DAILY,
        fqType: FqType = FqType.QFQ,
    ): KLine?

    suspend fun insertAll(
        assetId: String,
        klines: List<KLine>,
        period: KLinePeriod = KLinePeriod.DAILY,
        fqType: FqType = FqType.QFQ,
    )

    /** Replaces the cached tail from the inclusive ISO `yyyy-MM-dd` [startDate]. */
    suspend fun replaceFromDate(
        assetId: String,
        startDate: String,
        klines: List<KLine>,
        period: KLinePeriod = KLinePeriod.DAILY,
        fqType: FqType = FqType.QFQ,
    ) = insertAll(assetId, klines, period, fqType)

    suspend fun deleteByAssetId(assetId: String)

    /** Whether the initial provider-available history fetch has succeeded for this cache partition. */
    suspend fun isFullHistoryLoaded(
        assetId: String,
        period: KLinePeriod = KLinePeriod.DAILY,
        fqType: FqType = FqType.QFQ,
    ): Boolean = false

    /** Marks the initial history fetch as completed so raw-price requests can refresh incrementally. */
    suspend fun markFullHistoryLoaded(
        assetId: String,
        period: KLinePeriod = KLinePeriod.DAILY,
        fqType: FqType = FqType.QFQ,
    ) {}
}
