package com.yoke.gainful.domain.usecase.quote

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.WatchlistRepository
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.flow.first

/**
 * Resolves the stocks that should participate in periodic quote refreshes.
 *
 * The universe is the deduplicated union of every bought or sold asset (including closed
 * positions) and every followed quote id. Dividend-only assets are excluded because they do not
 * produce a holding or closed position. Assets that only remain in the local asset table after a
 * watchlist removal or transaction deletion are intentionally excluded. Watchlist ids are used
 * directly so entries synced from the server do not require a local asset row.
 */
class GetQuoteUniverseUseCase(
    private val transactionRepository: TransactionRepository,
    private val assetRepository: AssetRepository,
    private val watchlistRepository: WatchlistRepository,
) {
    suspend operator fun invoke(): List<String> {
        val transactions = transactionRepository.getTransactions().first()
        val assets = assetRepository.getAssets().first()
        val watchlist = watchlistRepository.entries.first()
        val assetByKey = buildAssetLookup(assets)

        return buildList {
            transactions.forEach { transaction ->
                if (transaction.type == TransactionType.DIVIDEND) return@forEach
                assetByKey[transaction.assetId]
                    ?.quoteId
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::add)
            }
            watchlist.forEach { entry ->
                if (entry.quoteId.isNotBlank()) add(entry.quoteId)
            }
        }.distinct()
    }

    private fun buildAssetLookup(assets: List<Asset>): Map<String, Asset> {
        val lookup = mutableMapOf<String, Asset>()
        assets.forEach { asset ->
            listOf(asset.unifiedCode.ifBlank { asset.code }, asset.code, asset.innerCode)
                .filter { it.isNotBlank() }
                .forEach { key ->
                    val current = lookup[key]
                    if (current == null || (current.quoteId.isBlank() && asset.quoteId.isNotBlank())) {
                        lookup[key] = asset
                    }
                }
        }
        return lookup
    }
}
