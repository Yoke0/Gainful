package com.yoke.gainful.feature.dashboard.di

import com.yoke.gainful.feature.dashboard.DashboardViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val dashboardViewModelModule =
    module {
        viewModel {
            DashboardViewModel(
                getHoldingsDisplayUseCase = get(),
                getTransactionsUseCase = get(),
                getPnlDataUseCase = get(),
                getTodayPnlUseCase = get(),
                assetRepository = get(),
                stockPriceFetchService = get(),
                appSettingsRepository = get(),
                computePnlUseCase = get(),
                kLineFetchService = get(),
            )
        }
    }
