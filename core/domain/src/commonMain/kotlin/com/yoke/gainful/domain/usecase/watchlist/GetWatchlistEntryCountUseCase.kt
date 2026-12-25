package com.yoke.gainful.domain.usecase.watchlist

import com.yoke.gainful.data.repository.WatchlistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Observes the stored watchlist size, including entries that cannot be displayed yet. */
class GetWatchlistEntryCountUseCase(
    private val watchlistRepository: WatchlistRepository,
) {
    operator fun invoke(): Flow<Int> = watchlistRepository.entries.map { it.size }
}
