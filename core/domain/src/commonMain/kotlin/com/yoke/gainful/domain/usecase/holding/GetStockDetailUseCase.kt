package com.yoke.gainful.domain.usecase.holding

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.domain.usecase.quote.EnsureKLinesUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.ChartPeriod
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.StockPositionStatus
import com.yoke.gainful.model.StockPositionSummary
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Loads the stock detail with a cache-first strategy.
 *
 * [getCachedDetail] returns only local data (assets, transactions, cached quote and cached daily
 * K-lines) so the UI can render immediately. [invoke] refreshes the live quote and the daily
 * K-lines, writes both back to the cache and falls back to cached values when the network fails.
 */
class GetStockDetailUseCase(
    private val assetRepository: AssetRepository,
    private val marketRepository: MarketRepository,
    private val transactionRepository: TransactionRepository,
    private val quoteCacheRepository: QuoteCacheRepository,
    private val ensureKLines: EnsureKLinesUseCase,
    private val now: () -> Instant = { Clock.System.now() },
    private val timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
) {
    suspend operator fun invoke(stockCode: String): StockDetailResult {
        val context = resolveContext(stockCode)
        val quote = context.quoteId?.let { resolveLiveQuote(it) }
        val kLines =
            context.quoteId?.let {
                ensureKLines(
                    assetId = context.cacheAssetId,
                    quoteId = it,
                    period = KLinePeriod.DAILY,
                    fqType = FqType.NONE,
                    ensureFullHistory = true,
                ).ifEmpty { ensureKLines.cached(context.cacheAssetId, KLinePeriod.DAILY, FqType.QFQ) }
            } ?: emptyList()

        return context.toResult(
            quote = quote,
            kLines = kLines,
            holdingDays = holdingDays(context.transactions, context.position, kLines),
        )
    }

    /** Local-only detail used for instant cache-first rendering; never touches the network. */
    suspend fun getCachedDetail(stockCode: String): StockDetailResult {
        val context = resolveContext(stockCode)
        val quote = context.quoteId?.let { resolveCachedQuote(it) }
        val kLines =
            context.quoteId?.let {
                cachedChartKLines(context.cacheAssetId, KLinePeriod.DAILY)
            } ?: emptyList()

        return context.toResult(
            quote = quote,
            kLines = kLines,
            holdingDays = holdingDays(context.transactions, context.position, kLines),
        )
    }

    suspend fun getCachedKLines(
        quoteId: String,
        period: ChartPeriod,
    ): List<KLine> {
        if (quoteId.isBlank() || period.isTrends) return emptyList()
        val kLinePeriod = period.toKLinePeriod() ?: return emptyList()
        return cachedChartKLines(resolveCacheAssetId(quoteId), kLinePeriod)
    }

    suspend fun fetchKLines(
        quoteId: String,
        period: ChartPeriod,
    ): List<KLine> {
        if (quoteId.isBlank() || period.isTrends) return emptyList()
        val kLinePeriod = period.toKLinePeriod() ?: return emptyList()
        val assetId = resolveCacheAssetId(quoteId)
        return ensureKLines(
            assetId = assetId,
            quoteId = quoteId,
            period = kLinePeriod,
            fqType = FqType.NONE,
            ensureFullHistory = true,
        ).ifEmpty { ensureKLines.cached(assetId, kLinePeriod, FqType.QFQ) }
    }

    private data class DetailContext(
        val stockCode: String,
        val asset: Asset?,
        val quoteId: String?,
        val cacheAssetId: String,
        val transactions: List<Transaction>,
        val position: StockPositionSummary,
    ) {
        fun toResult(
            quote: StockQuote?,
            kLines: List<KLine>,
            holdingDays: Int?,
        ): StockDetailResult =
            StockDetailResult(
                code = stockCode,
                name = asset?.name ?: stockCode,
                pinYin = asset?.pinYin ?: "",
                quoteId = quoteId,
                quote = quote,
                position = position,
                transactions = transactions,
                kLines = kLines,
                holdingDays = holdingDays,
            )
    }

    private suspend fun resolveContext(stockCode: String): DetailContext {
        val assets = assetRepository.getAssets().firstOrNull() ?: emptyList()
        val matches =
            assets.filter {
                it.code == stockCode || it.unifiedCode == stockCode || it.innerCode == stockCode
            }
        val asset = matches.firstOrNull { it.quoteId.isNotBlank() } ?: matches.firstOrNull()

        val quoteId = asset?.quoteId?.takeIf { it.isNotBlank() }

        val transactions = transactionRepository.getTransactions().firstOrNull() ?: emptyList()
        val assetTransactions =
            transactions.filter {
                it.assetId == stockCode || it.assetId == asset?.unifiedCode || it.assetId == asset?.innerCode
            }

        val position = summarizePosition(assetTransactions)

        return DetailContext(
            stockCode = stockCode,
            asset = asset,
            quoteId = quoteId,
            cacheAssetId = asset.cacheAssetId(stockCode),
            transactions = assetTransactions.sortedByDescending { it.tradeDate },
            position = position,
        )
    }

    /**
     * Raw bars keep trade markers aligned with execution prices. Until the raw history is fetched,
     * fall back to the adjusted bars written by the background sync so the chart still renders.
     */
    private suspend fun cachedChartKLines(
        assetId: String,
        period: KLinePeriod,
    ): List<KLine> =
        ensureKLines.cached(assetId, period, FqType.NONE)
            .ifEmpty { ensureKLines.cached(assetId, period, FqType.QFQ) }

    /** Live quote wins and is written back to the cache; unusable live prices fall back to cache. */
    private suspend fun resolveLiveQuote(quoteId: String): StockQuote? {
        val requestedAt = now().toEpochMilliseconds()
        val cachedQuote = resolveCachedQuote(quoteId)
        val liveQuote = bestEffort { marketRepository.getQuote(quoteId) }?.takeIf { it.hasUsablePrice() }
        if (liveQuote == null) return resolveCachedQuote(quoteId) ?: cachedQuote

        val stored =
            bestEffort {
                // Merge trends at write time and do not overwrite snapshots from newer requests.
                quoteCacheRepository.upsertQuote(quoteId, liveQuote, requestedAt)
                true
            } == true
        return if (stored) resolveCachedQuote(quoteId) ?: liveQuote else liveQuote
    }

    private suspend fun resolveCachedQuote(quoteId: String): StockQuote? =
        bestEffort { quoteCacheRepository.getByQuoteIds(listOf(quoteId)).firstOrNull() }
            ?.quote
            ?.takeIf { it.hasUsablePrice() }

    private suspend fun resolveCacheAssetId(quoteId: String): String {
        val assets = assetRepository.getAssets().firstOrNull() ?: emptyList()
        return assets.firstOrNull { it.quoteId == quoteId }.cacheAssetId(quoteId)
    }

    private fun Asset?.cacheAssetId(fallback: String): String =
        this
            ?.unifiedCode
            ?.takeIf { it.isNotBlank() }
            ?: this?.code?.takeIf { it.isNotBlank() }
            ?: fallback

    private fun ChartPeriod.toKLinePeriod(): KLinePeriod? =
        when (klt) {
            1 -> KLinePeriod.MIN_1
            5 -> KLinePeriod.MIN_5
            15 -> KLinePeriod.MIN_15
            30 -> KLinePeriod.MIN_30
            60 -> KLinePeriod.MIN_60
            101 -> KLinePeriod.DAILY
            102 -> KLinePeriod.WEEKLY
            103 -> KLinePeriod.MONTHLY
            else -> null
        }

    private fun StockQuote.hasUsablePrice(): Boolean = latestPrice.isFinite() && latestPrice > 0.0

    private suspend fun <T> bestEffort(block: suspend () -> T): T? =
        try {
            block()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        }

    private fun holdingDays(
        transactions: List<Transaction>,
        position: StockPositionSummary,
        kLines: List<KLine>,
    ): Int? {
        if (position.status == StockPositionStatus.NONE) return null
        val firstBuyDate =
            transactions
                .filter { it.type == TransactionType.BUY }
                .minOfOrNull { it.tradeDate }
                ?.toLocalDate()
                ?: return null
        val today = now().toLocalDateTime(timeZone).date
        val endDate =
            when (position.status) {
                StockPositionStatus.HOLDING -> latestTradingDate(kLines, today) ?: today
                StockPositionStatus.CLOSED -> position.lastSellDate.takeIf { it > 0L }?.toLocalDate() ?: return null
                StockPositionStatus.NONE -> return null
            }
        return (endDate.toEpochDays() - firstBuyDate.toEpochDays()).coerceAtLeast(0L).toInt()
    }

    private fun latestTradingDate(
        kLines: List<KLine>,
        today: LocalDate,
    ): LocalDate? =
        kLines
            .mapNotNull { line ->
                runCatching { LocalDate.parse(line.date.take(10)) }.getOrNull()
            }
            .filter { it <= today }
            .maxOrNull()

    private fun Long.toLocalDate(): LocalDate =
        Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone).date

    private fun summarizePosition(transactions: List<Transaction>): StockPositionSummary {
        var quantity = 0.0
        var boughtQuantity = 0.0
        var soldQuantity = 0.0
        var totalBuys = 0.0
        var totalSells = 0.0
        var totalDividends = 0.0
        var lastSellPrice = 0.0
        var lastSellDate = 0L
        var todayBuyQuantity = 0.0
        var todaySellQuantity = 0.0
        var todayBuyAmount = 0.0
        var todaySellAmount = 0.0

        val today = now().toLocalDateTime(timeZone).date

        transactions.sortedWith(compareBy({ it.tradeDate }, { it.timestamp })).forEach { tx ->
            val isToday =
                Instant.fromEpochMilliseconds(tx.tradeDate).toLocalDateTime(timeZone).date == today
            when (tx.type) {
                TransactionType.BUY -> {
                    totalBuys += tx.amount
                    quantity += tx.quantity
                    boughtQuantity += tx.quantity
                    if (isToday) {
                        todayBuyQuantity += tx.quantity
                        todayBuyAmount += tx.amount
                    }
                }

                TransactionType.SELL -> {
                    totalSells += tx.amount
                    quantity -= tx.quantity
                    soldQuantity += tx.quantity
                    lastSellPrice = tx.price
                    lastSellDate = tx.tradeDate
                    if (isToday) {
                        todaySellQuantity += tx.quantity
                        todaySellAmount += tx.amount
                    }
                }

                TransactionType.DIVIDEND -> {
                    totalDividends += tx.amount
                }
            }
        }

        val status =
            when {
                quantity > 0.0 -> StockPositionStatus.HOLDING
                totalSells > 0.0 -> StockPositionStatus.CLOSED
                else -> StockPositionStatus.NONE
            }
        val averageCost =
            if (quantity > 0.0) {
                (totalBuys - totalDividends - totalSells) / quantity
            } else {
                0.0
            }
        val buyAveragePrice =
            if (boughtQuantity > 0.0) {
                totalBuys / boughtQuantity
            } else {
                0.0
            }

        return StockPositionSummary(
            status = status,
            quantity = quantity,
            averageCost = averageCost,
            boughtQuantity = boughtQuantity,
            soldQuantity = soldQuantity,
            buyAveragePrice = buyAveragePrice,
            totalBuys = totalBuys,
            totalSells = totalSells,
            totalDividends = totalDividends,
            lastSellPrice = lastSellPrice,
            lastSellDate = lastSellDate,
            todayBuyQuantity = todayBuyQuantity,
            todaySellQuantity = todaySellQuantity,
            todayBuyAmount = todayBuyAmount,
            todaySellAmount = todaySellAmount,
        )
    }
}

data class StockDetailResult(
    val code: String,
    val name: String,
    val pinYin: String,
    val quoteId: String?,
    val quote: StockQuote?,
    val position: StockPositionSummary,
    val transactions: List<Transaction>,
    val kLines: List<KLine>,
    val holdingDays: Int? = null,
)
