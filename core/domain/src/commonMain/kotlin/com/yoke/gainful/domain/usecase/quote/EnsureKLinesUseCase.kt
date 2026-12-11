package com.yoke.gainful.domain.usecase.quote

import com.yoke.gainful.data.repository.KLineCacheRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * Loads K-lines cache-first and refreshes the missing raw-price tail.
 *
 * The first provider-available history fetch is remembered in cache metadata. Later raw-price
 * requests start from the latest bar, or the start of its weekly/monthly bucket, to refresh unfinished
 * bars. Adjusted series refresh their cached range because corporate actions can reprice history.
 * Provider retention limits still apply, especially for minute bars. Network failures use the cache.
 */
class EnsureKLinesUseCase(
    private val marketRepository: MarketRepository,
    private val kLineCacheRepository: KLineCacheRepository,
) {
    suspend fun cached(
        assetId: String,
        period: KLinePeriod,
        fqType: FqType,
    ): List<KLine> = kLineCacheRepository.getByAssetId(assetId, period, fqType)

    suspend operator fun invoke(
        assetId: String,
        quoteId: String,
        period: KLinePeriod,
        fqType: FqType,
        initialStartDate: String? = null,
        endDate: String? = null,
        ensureFullHistory: Boolean = false,
    ): List<KLine> {
        val cached = cached(assetId, period, fqType)
        if (quoteId.isBlank()) return cached

        val fullHistoryLoaded = kLineCacheRepository.isFullHistoryLoaded(assetId, period, fqType)
        val fullFetch = ensureFullHistory && (!fullHistoryLoaded || cached.isEmpty())
        val earliestCachedDate = cached.firstOrNull()?.let { apiDate(it.date) }
        val adjusted = fqType != FqType.NONE
        val startDate =
            when {
                fullFetch -> FULL_HISTORY_START

                // Backfill when the caller needs a range older than the cached prefix, e.g. after
                // importing transactions that predate the previous first buy date.
                initialStartDate != null &&
                    (earliestCachedDate == null || initialStartDate < earliestCachedDate) -> initialStartDate

                // Corporate actions can reprice the entire adjusted series. Never mix an old
                // adjusted prefix with a newly adjusted tail; keep the sync's full-range refresh.
                adjusted && cached.isNotEmpty() -> apiDate(cached.first().date)

                cached.isNotEmpty() -> apiDate(bucketStart(cached.last().date, period))

                else -> FULL_HISTORY_START
            }

        val fetched =
            try {
                marketRepository.getKLines(
                    secId = quoteId,
                    period = period,
                    fqType = fqType,
                    startDate = startDate,
                    endDate =
                        if (adjusted && endDate != null) {
                            maxOf(endDate, cached.lastOrNull()?.let { apiDate(it.date) } ?: endDate)
                        } else {
                            endDate ?: DEFAULT_END_DATE
                        },
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                return cached
            }

        if (fetched.isEmpty()) return cached

        val merged = mergeKLines(cached, fetched, period)
        val stored =
            try {
                if (period == KLinePeriod.WEEKLY || period == KLinePeriod.MONTHLY) {
                    // The provider may move an unfinished aggregate's date within its bucket.
                    // Replace the overlapping tail atomically so old labels do not survive in Room.
                    val fromDate = fetched.minOf { bucketStart(it.date, period) }
                    kLineCacheRepository.replaceFromDate(
                        assetId,
                        fromDate,
                        merged.filter { it.date >= fromDate },
                        period,
                        fqType,
                    )
                } else {
                    kLineCacheRepository.insertAll(assetId, fetched, period, fqType)
                }
                true
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                false
            }

        if (fullFetch && stored) {
            try {
                kLineCacheRepository.markFullHistoryLoaded(assetId, period, fqType)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // The marker is an optimization; keep the fetched bars even if it cannot be stored.
            }
        }

        return merged
    }

    internal fun mergeKLines(
        cached: List<KLine>,
        fetched: List<KLine>,
        period: KLinePeriod = KLinePeriod.DAILY,
    ): List<KLine> = (cached + fetched).associateBy { bucketStart(it.date, period) }.values.sortedBy { it.date }

    private fun bucketStart(date: String, period: KLinePeriod): String =
        when (period) {
            KLinePeriod.WEEKLY -> {
                val day = LocalDate.parse(date.take(10))
                (day - DatePeriod(days = day.dayOfWeek.ordinal)).toString()
            }

            KLinePeriod.MONTHLY -> {
                date.take(7) + "-01"
            }

            else -> {
                date
            }
        }

    /** Converts `yyyy-MM-dd` or `yyyy-MM-dd HH:mm` K-line dates to the API's `yyyyMMdd` format. */
    internal fun apiDate(date: String): String = date.take(10).replace("-", "")

    private companion object {
        const val FULL_HISTORY_START = "0"
        const val DEFAULT_END_DATE = "20500101"
    }
}
