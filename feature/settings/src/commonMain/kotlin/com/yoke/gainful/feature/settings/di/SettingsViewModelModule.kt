package com.yoke.gainful.feature.settings.di

import com.yoke.gainful.data.repository.TransactionWriteCoordinator
import com.yoke.gainful.feature.settings.`import`.ImportViewModel
import com.yoke.gainful.feature.settings.overview.SettingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val settingsViewModelModule =
    module {
        viewModel {
            SettingsViewModel(
                repository = get(),
                getTransactionsWithAssetsOnceUseCase = get(),
                authRepository = get(),
                getTransactionsUseCase = get(),
                accountDataChecker = get(),
                accountSessionManager = get(),
            )
        }
        viewModel {
            ImportViewModel(
                transactionRepository = get(),
                syncQueueRepository = get(),
                transactionSyncRepository = get(),
                authRepository = get(),
                getTransactionsWithAssetsOnceUseCase = get(),
                assetRepository = get(),
                searchAssetsUseCase = get(),
                importRepository = get(),
                writeCoordinator = get<TransactionWriteCoordinator>(),
            )
        }
    }
