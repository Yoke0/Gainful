package com.yoke.gainful.domain.usecase.watchlist

import com.yoke.gainful.data.repository.WatchlistRepository

class RemoveFromWatchlistUseCase(
    private val watchlistRepository: WatchlistRepository,
) {
    suspend operator fun invoke(quoteId: String) {
        watchlistRepository.remove(quoteId)
    }
}
