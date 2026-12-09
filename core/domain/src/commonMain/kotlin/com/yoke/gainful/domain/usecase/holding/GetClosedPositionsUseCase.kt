package com.yoke.gainful.domain.usecase.holding

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.ClosedPosition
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

class GetClosedPositionsUseCase(
    private val transactionRepository: TransactionRepository,
    private val assetRepository: AssetRepository,
    private val quoteCacheRepository: QuoteCacheRepository,
    private val ensureQuotes: EnsureQuotesUseCase,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<List<ClosedPosition>> {
        return combine(
            transactionRepository.getTransactions(),
            assetRepository.getAssets(),
        ) { transactions, assets ->
            computeClosedPositions(transactions, assets)
        }.flatMapLatest { positions ->
            val quoteIds = positions.mapNotNull { it.quoteId.takeIf { quoteId -> quoteId.isNotBlank() } }.distinct()
            if (quoteIds.isEmpty()) {
                flowOf(positions)
            } else {
                channelFlow {
                    // Quotes enrich historical positions; network latency must not delay
                    // their first emission or the rest of the combined portfolio.
                    launch { ensureQuotes(quoteIds) }
                    quoteCacheRepository.getByQuoteIdsFlow(quoteIds)
                        .collect { snapshots -> send(mergeWithSnapshots(positions, snapshots)) }
                }
            }
        }
    }

    private fun mergeWithSnapshots(
        positions: List<ClosedPosition>,
        snapshots: List<QuoteSnapshot>,
    ): List<ClosedPosition> {
        if (snapshots.isEmpty()) return positions
        val snapshotMap = snapshots.associateBy { it.quoteId }
        return positions.map { position ->
            val snapshot = snapshotMap[position.quoteId] ?: return@map position
            position.copy(
                currentPrice = snapshot.quote.latestPrice,
                preClose = snapshot.quote.preClose,
                changePercent = snapshot.quote.changePercent,
                changeAmount = snapshot.quote.changeAmount,
                trends = snapshot.trends,
            )
        }
    }

    private fun computeClosedPositions(
        transactions: List<Transaction>,
        assets: List<Asset>,
    ): List<ClosedPosition> {
        val assetMap =
            assets
                .groupBy { it.unifiedCode.ifBlank { it.code } }
                .mapValues { (_, group) -> group.firstOrNull { it.quoteId.isNotBlank() } ?: group.first() }

        return transactions
            .groupBy { it.assetId }
            .mapNotNull { (assetId, txList) ->
                computeSingleClosedPosition(assetId, txList, assetMap)
            }
    }

    private fun computeSingleClosedPosition(
        assetId: String,
        transactions: List<Transaction>,
        assetMap: Map<String, Asset>,
    ): ClosedPosition? {
        var quantity = 0.0
        var boughtQuantity = 0.0
        var soldQuantity = 0.0
        var totalBuys = 0.0
        var totalSells = 0.0
        var totalDividends = 0.0
        var lastSellPrice = 0.0
        var lastSellDate = 0L

        transactions
            .sortedWith(compareBy({ it.tradeDate }, { it.timestamp }))
            .forEach { tx ->
                when (tx.type) {
                    TransactionType.BUY -> {
                        totalBuys += tx.amount
                        quantity += tx.quantity
                        boughtQuantity += tx.quantity
                    }

                    TransactionType.SELL -> {
                        totalSells += tx.amount
                        quantity -= tx.quantity
                        soldQuantity += tx.quantity
                        lastSellPrice = tx.price
                        lastSellDate = tx.tradeDate
                    }

                    TransactionType.DIVIDEND -> {
                        totalDividends += tx.amount
                    }
                }
            }

        if (quantity > 0 || totalSells == 0.0) return null

        val asset = assetMap[assetId]
        return ClosedPosition(
            assetId = assetId,
            code = asset?.code ?: assetId,
            name = asset?.name ?: assetId,
            pinYin = asset?.pinYin ?: "",
            lastSellPrice = lastSellPrice,
            lastSellDate = lastSellDate,
            totalBuys = totalBuys,
            totalSells = totalSells,
            totalDividends = totalDividends,
            quoteId = asset?.quoteId.orEmpty(),
            quantity = soldQuantity,
            averageCost = if (boughtQuantity > 0) totalBuys / boughtQuantity else 0.0,
        )
    }
}
