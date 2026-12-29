package com.yoke.gainful.domain.usecase.holding

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

class GetHoldingsDisplayUseCase(
    private val transactionRepository: TransactionRepository,
    private val assetRepository: AssetRepository,
    private val quoteCacheRepository: QuoteCacheRepository,
    private val ensureQuotes: EnsureQuotesUseCase,
    private val now: () -> Instant = { Clock.System.now() },
) {
    /**
     * Set [awaitQuotes] for one-shot consumers that require missing quotes before their first
     * result. Set [refreshTrends] to false when the consumer only needs prices (for example a widget).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(
        awaitQuotes: Boolean = false,
        refreshTrends: Boolean = true,
    ): Flow<List<HoldingDisplay>> {
        return combine(
            transactionRepository.getTransactions(),
            assetRepository.getAssets(),
        ) { transactions, assets ->
            Pair(transactions, assets)
        }.flatMapLatest { (transactions, assets) ->
            val holdings = computeHoldings(transactions, assets)
            val quoteIds = holdings.map { it.quoteId }.filter { it.isNotBlank() }.distinct()
            if (quoteIds.isEmpty()) {
                flowOf(holdings.withEmptyQuotes())
            } else {
                channelFlow {
                    if (awaitQuotes) {
                        ensureQuotes(quoteIds, refreshTrends = refreshTrends)
                    } else {
                        launch { ensureQuotes(quoteIds, refreshTrends = refreshTrends) }
                    }
                    quoteCacheRepository.getByQuoteIdsFlow(quoteIds)
                        .collect { snapshots ->
                            // Re-evaluate today's cash flows as quotes update across midnight.
                            send(mergeWithSnapshots(computeHoldings(transactions, assets), snapshots))
                        }
                }
            }
        }
    }

    private fun mergeWithSnapshots(
        holdings: List<HoldingDisplay>,
        snapshots: List<QuoteSnapshot>,
    ): List<HoldingDisplay> {
        val snapshotMap = snapshots.associateBy { it.quoteId }

        return holdings.map { hd ->
            val snapshot = snapshotMap[hd.quoteId] ?: return@map hd
            hd.copy(
                currentPrice = snapshot.quote.latestPrice,
                preClose = snapshot.quote.preClose,
                changePercent = snapshot.quote.changePercent,
                changeAmount = snapshot.quote.changeAmount,
                trends = snapshot.trends,
            )
        }
    }

    private fun List<HoldingDisplay>.withEmptyQuotes(): List<HoldingDisplay> {
        return map { it.copy(currentPrice = 0.0, changePercent = 0.0, changeAmount = 0.0, trends = emptyList()) }
    }

    private fun computeHoldings(
        transactions: List<Transaction>,
        assets: List<Asset>,
    ): List<HoldingDisplay> {
        val assetMap =
            assets
                .groupBy { it.unifiedCode.ifBlank { it.code } }
                .mapValues { (_, group) -> group.firstOrNull { it.quoteId.isNotBlank() } ?: group.first() }

        val timeZone = TimeZoneContext.System.currentTimeZone()
        val today = now().toLocalDateTime(timeZone).date
        return transactions
            .groupBy { it.assetId }
            .mapNotNull { (assetId, txList) -> computeSingleHolding(assetId, txList, assetMap, today, timeZone) }
    }

    private fun computeSingleHolding(
        assetId: String,
        transactions: List<Transaction>,
        assetMap: Map<String, Asset>,
        today: LocalDate,
        timeZone: TimeZone,
    ): HoldingDisplay? {
        var quantity = 0.0
        var totalBuys = 0.0
        var totalSells = 0.0
        var totalDividends = 0.0
        var todayBuyQuantity = 0.0
        var todaySellQuantity = 0.0
        var todayBuyAmount = 0.0
        var todaySellAmount = 0.0
        var todayDividendAmount = 0.0

        transactions.sortedBy { it.timestamp }.forEach { tx ->
            val isToday = Instant.fromEpochMilliseconds(tx.tradeDate).toLocalDateTime(timeZone).date == today
            when (tx.type) {
                TransactionType.BUY -> {
                    totalBuys += tx.amount
                    quantity += tx.quantity
                    if (isToday) {
                        todayBuyQuantity += tx.quantity
                        todayBuyAmount += tx.amount
                    }
                }

                TransactionType.SELL -> {
                    totalSells += tx.amount
                    quantity -= tx.quantity
                    if (isToday) {
                        todaySellQuantity += tx.quantity
                        todaySellAmount += tx.amount
                    }
                }

                TransactionType.DIVIDEND -> {
                    totalDividends += tx.amount
                    if (isToday) todayDividendAmount += tx.amount
                }
            }
        }

        if (quantity <= 0) return null

        val averageCost = if (quantity > 0) (totalBuys - totalDividends - totalSells) / quantity else 0.0
        val asset = assetMap[assetId]
        return HoldingDisplay(
            id = assetId,
            assetId = assetId,
            code = asset?.code ?: assetId,
            name = asset?.name ?: assetId,
            pinYin = asset?.pinYin ?: "",
            quoteId = asset?.quoteId ?: "",
            quantity = quantity,
            averageCost = averageCost,
            currentPrice = 0.0,
            preClose = 0.0,
            changePercent = 0.0,
            changeAmount = 0.0,
            totalBuys = totalBuys,
            totalSells = totalSells,
            totalDividends = totalDividends,
            todayBuyQuantity = todayBuyQuantity,
            todaySellQuantity = todaySellQuantity,
            todayBuyAmount = todayBuyAmount,
            todaySellAmount = todaySellAmount,
            todayDividendAmount = todayDividendAmount,
        )
    }
}
