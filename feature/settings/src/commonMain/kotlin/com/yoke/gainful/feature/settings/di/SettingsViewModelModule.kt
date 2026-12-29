package com.yoke.gainful.feature.settings.di

import com.yoke.gainful.data.repository.SyncRequestSink
import com.yoke.gainful.data.repository.TransactionWriteCoordinator
import com.yoke.gainful.feature.settings.`import`.ImportViewModel
import com.yoke.gainful.feature.settings.overview.SettingsViewModel
import com.yoke.gainful.sync.SyncCoordinator
import com.yoke.gainful.sync.SyncStatusService
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val settingsViewModelModule =
    module {
        viewModel {
            val syncCoordinator = get<SyncCoordinator>()
            SettingsViewModel(
                repository = get(),
                getTransactionsWithAssetsOnceUseCase = get(),
                authRepository = get(),
                getTransactionsUseCase = get(),
                accountDataChecker = get(),
                accountSessionController = get(),
                syncStatusSource = get<SyncStatusService>(),
                retrySync = syncCoordinator::retrySync,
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
                syncRequests = get<SyncRequestSink>(),
            )
        }
    }
