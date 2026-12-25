package com.yoke.gainful.domain.usecase.watchlist

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.WatchlistRepository
import com.yoke.gainful.domain.usecase.holding.GetHoldingsUseCase
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.WatchlistEntry
import com.yoke.gainful.model.WatchlistItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Observes the locally persisted watchlist order and enriches every entry with
 * the latest cached quote, plus a flag telling whether the stock is currently held.
 */
class GetWatchlistUseCase(
    private val watchlistRepository: WatchlistRepository,
    private val assetRepository: AssetRepository,
    private val quoteCacheRepository: QuoteCacheRepository,
    private val getHoldingsUseCase: GetHoldingsUseCase,
    private val ensureQuotes: EnsureQuotesUseCase,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<List<WatchlistItem>> {
        return combine(
            watchlistRepository.entries,
            assetRepository.getAssets(),
            getHoldingsUseCase(),
        ) { entries, assets, holdings ->
            Triple(entries, assets, holdings.map { it.assetId }.toSet())
        }.distinctUntilChanged()
            .flatMapLatest { (entries, assets, holdingAssetIds) ->
                if (entries.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    val quoteIds = entries.map { it.quoteId }
                    channelFlow {
                        // Local membership and order must not wait for network quotes.
                        launch { ensureQuotes(quoteIds) }
                        quoteCacheRepository.getByQuoteIdsFlow(quoteIds).collect { snapshots ->
                            send(
                                mergeWatchlist(
                                    entries = entries,
                                    assets = assets,
                                    snapshots = snapshots,
                                    holdingAssetIds = holdingAssetIds,
                                ),
                            )
                        }
                    }
                }
            }
    }
}

/**
 * Pure merge step: keeps the persisted order, resolves display fields from the asset table
 * (pinyin) and the quote cache (name/price/trends), and marks holdings.
 *
 * Entries that can be resolved by neither the asset table nor the quote cache are dropped.
 */
internal fun mergeWatchlist(
    entries: List<WatchlistEntry>,
    assets: List<Asset>,
    snapshots: List<QuoteSnapshot>,
    holdingAssetIds: Set<String>,
): List<WatchlistItem> {
    val assetsByQuoteId = assets.filter { it.quoteId.isNotBlank() }.associateBy { it.quoteId }
    val snapshotsByQuoteId = snapshots.associateBy { it.quoteId }

    return entries.mapNotNull { entry ->
        val quoteId = entry.quoteId
        val asset = assetsByQuoteId[quoteId]
        val snapshot = snapshotsByQuoteId[quoteId]
        if (asset == null && snapshot == null) return@mapNotNull null

        WatchlistItem(
            quoteId = quoteId,
            code = asset?.code ?: snapshot?.code.orEmpty(),
            name = snapshot?.name?.takeIf { it.isNotBlank() } ?: asset?.name.orEmpty(),
            pinYin = asset?.pinYin.orEmpty(),
            price = snapshot?.quote?.latestPrice ?: 0.0,
            changeAmount = snapshot?.quote?.changeAmount ?: 0.0,
            changePercent = snapshot?.quote?.changePercent ?: 0.0,
            preClose = snapshot?.quote?.preClose ?: 0.0,
            trends = snapshot?.trends.orEmpty(),
            hasQuote = snapshot != null,
            isHolding = asset?.isHeld(holdingAssetIds) ?: false,
            lastUpdated = snapshot?.lastUpdated ?: 0L,
            followedAt = entry.followedAt,
        )
    }
}

private fun Asset.isHeld(holdingAssetIds: Set<String>): Boolean =
    holdingAssetIds.contains(unifiedCode.ifBlank { code }) ||
        holdingAssetIds.contains(code) ||
        holdingAssetIds.contains(innerCode)
