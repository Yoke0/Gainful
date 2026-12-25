package com.yoke.gainful.feature.watchlist.di

import com.yoke.gainful.feature.watchlist.overview.WatchlistViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val watchlistViewModelModule =
    module {
        viewModel {
            WatchlistViewModel(
                getWatchlistUseCase = get(),
                getWatchlistEntryCountUseCase = get(),
                searchAssetsUseCase = get(),
                addToWatchlistUseCase = get(),
                removeFromWatchlistUseCase = get(),
                reorderWatchlistUseCase = get(),
                marketRepository = get(),
                stockPriceFetchService = get(),
                appSettingsRepository = get(),
            )
        }
    }
