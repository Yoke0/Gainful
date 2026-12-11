package com.yoke.gainful.feature.holdings.di

import com.yoke.gainful.feature.holdings.detail.StockDetailViewModel
import com.yoke.gainful.feature.holdings.overview.HoldingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val holdingsViewModelModule =
    module {
        viewModel {
            HoldingsViewModel(
                getHoldingsDisplayUseCase = get(),
                getClosedPositionsUseCase = get(),
                getTransactionsUseCase = get(),
                getTransactionsByAssetUseCase = get(),
                ensureQuotesUseCase = get(),
            )
        }
        viewModel { params -> StockDetailViewModel(get(), params.get(), params.get(), params.get()) }
    }
