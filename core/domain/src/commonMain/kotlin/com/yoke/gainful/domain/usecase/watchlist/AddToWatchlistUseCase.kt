package com.yoke.gainful.domain.usecase.watchlist

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.WatchlistRepository
import com.yoke.gainful.model.Asset

/**
 * Follows an asset: the asset row is cached locally (so the detail page and the periodic
 * quote refresh can resolve it) and its quote id is appended to the watchlist order.
 */
class AddToWatchlistUseCase(
    private val watchlistRepository: WatchlistRepository,
    private val assetRepository: AssetRepository,
) {
    suspend operator fun invoke(asset: Asset) {
        if (asset.quoteId.isBlank()) return
        val existingAsset = assetRepository.getAssetByInnerCode(asset.innerCode)
        // Search results can omit metadata already used by holdings and detail pages.
        if (existingAsset?.quoteId != asset.quoteId) {
            assetRepository.insertAsset(asset)
        }
        watchlistRepository.add(asset.quoteId)
    }
}
