package com.yoke.gainful.domain.usecase.holding

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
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
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

class GetStockDetailUseCase(
    private val assetRepository: AssetRepository,
    private val marketRepository: MarketRepository,
    private val transactionRepository: TransactionRepository,
    private val quoteCacheRepository: QuoteCacheRepository,
    private val now: () -> Instant = { Clock.System.now() },
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) {
    suspend operator fun invoke(stockCode: String): StockDetailResult {
        val assets = assetRepository.getAssets().firstOrNull() ?: emptyList()
        val matches =
            assets.filter {
                it.code == stockCode || it.unifiedCode == stockCode || it.innerCode == stockCode
            }
        val asset = matches.firstOrNull { it.quoteId.isNotBlank() } ?: matches.firstOrNull()

        val quoteId = asset?.quoteId?.takeIf { it.isNotBlank() }
        val quote =
            if (quoteId != null) {
                bestEffort { marketRepository.getQuote(quoteId) }?.takeIf { it.hasUsablePrice() }
                    ?: bestEffort {
                        quoteCacheRepository.getByQuoteIds(listOf(quoteId)).firstOrNull()?.quote
                    }?.takeIf { it.hasUsablePrice() }
            } else {
                null
            }

        val transactions = transactionRepository.getTransactions().firstOrNull() ?: emptyList()
        val assetTransactions =
            transactions.filter {
                it.assetId == stockCode || it.assetId == asset?.unifiedCode || it.assetId == asset?.innerCode
            }

        val position = summarizePosition(assetTransactions)

        val kLines =
            if (quoteId != null) {
                bestEffort {
                    marketRepository.getKLines(quoteId, KLinePeriod.DAILY, fqType = FqType.NONE)
                } ?: emptyList()
            } else {
                emptyList()
            }

        return StockDetailResult(
            code = stockCode,
            name = asset?.name ?: stockCode,
            pinYin = asset?.pinYin ?: "",
            quoteId = quoteId,
            quote = quote,
            position = position,
            transactions = assetTransactions.sortedByDescending { it.tradeDate },
            kLines = kLines,
        )
    }

    suspend fun fetchKLines(quoteId: String, period: ChartPeriod): List<KLine> {
        if (quoteId.isBlank() || period.isTrends) return emptyList()
        val klt = period.klt ?: return emptyList()
        val kLinePeriod =
            when (klt) {
                1 -> KLinePeriod.MIN_1
                5 -> KLinePeriod.MIN_5
                15 -> KLinePeriod.MIN_15
                30 -> KLinePeriod.MIN_30
                60 -> KLinePeriod.MIN_60
                101 -> KLinePeriod.DAILY
                102 -> KLinePeriod.WEEKLY
                103 -> KLinePeriod.MONTHLY
                else -> KLinePeriod.DAILY
            }
        return bestEffort {
            // Raw (unadjusted) prices keep trade markers aligned with execution prices.
            marketRepository.getKLines(quoteId, kLinePeriod, fqType = FqType.NONE)
        } ?: emptyList()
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
)
