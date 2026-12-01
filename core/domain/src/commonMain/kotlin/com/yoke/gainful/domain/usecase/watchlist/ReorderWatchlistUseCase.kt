package com.yoke.gainful.domain.usecase.watchlist

import com.yoke.gainful.data.repository.WatchlistRepository

class ReorderWatchlistUseCase(
    private val watchlistRepository: WatchlistRepository,
) {
    suspend operator fun invoke(quoteIds: List<String>) {
        watchlistRepository.setOrder(quoteIds)
    }
}
