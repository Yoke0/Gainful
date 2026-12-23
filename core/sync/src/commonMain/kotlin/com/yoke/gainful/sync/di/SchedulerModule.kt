package com.yoke.gainful.sync.di

import com.yoke.gainful.data.account.TransactionMigrationStore
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.SyncLifecycleRegistry
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionWriteCoordinator
import com.yoke.gainful.sync.KLineFetchService
import com.yoke.gainful.sync.StockPriceFetchService
import com.yoke.gainful.sync.TransactionSyncService
import org.koin.dsl.module

val syncModule =
    module {
        single {
            StockPriceFetchService(
                assetRepository = get<AssetRepository>(),
                marketRepository = get<MarketRepository>(),
                quoteCacheRepository = get<QuoteCacheRepository>(),
                transactionRepository = get<TransactionRepository>(),
            )
        }
        single { KLineFetchService(get(), get(), get(), get()) }
        single {
            TransactionSyncService(
                transactionApi = get(),
                transactionRepository = get(),
                syncQueueRepository = get(),
                syncDataSource = get(),
                assetRepository = get(),
                searchAssetsUseCase = get(),
                authRepository = get(),
                transactionMigrationStore = get<TransactionMigrationStore>(),
                writeCoordinator = get<TransactionWriteCoordinator>(),
            ).also { service ->
                get<SyncLifecycleRegistry>().lifecycle = service
            }
        }
    }
