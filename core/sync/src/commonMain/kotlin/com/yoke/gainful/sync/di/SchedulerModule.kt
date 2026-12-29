package com.yoke.gainful.sync.di

import com.yoke.gainful.data.account.AccountDataScopeProvider
import com.yoke.gainful.data.account.TransactionMigrationStore
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.SyncLifecycleRegistry
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionWriteCoordinator
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.domain.usecase.quote.GetQuoteUniverseUseCase
import com.yoke.gainful.network.server.WatchlistApi
import com.yoke.gainful.sync.KLineFetchService
import com.yoke.gainful.sync.StockPriceFetchService
import com.yoke.gainful.sync.SyncCoordinator
import com.yoke.gainful.sync.TransactionSyncService
import com.yoke.gainful.sync.WatchlistSyncService
import org.koin.dsl.module

val syncModule =
    module {
        single {
            StockPriceFetchService(
                quoteUniverse = get<GetQuoteUniverseUseCase>(),
                ensureQuotes = get<EnsureQuotesUseCase>(),
                assetRepository = get<AssetRepository>(),
                quoteCacheRepository = get<QuoteCacheRepository>(),
                transactionRepository = get<TransactionRepository>(),
            )
        }
        single { KLineFetchService(get(), get(), get()) }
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
            )
        }
        single {
            WatchlistSyncService(
                watchlistApi = get<WatchlistApi>(),
                authRepository = get<AuthRepository>(),
                scopeProvider = get<AccountDataScopeProvider>(),
            )
        }
        single {
            SyncCoordinator(
                transactionSync = get<TransactionSyncService>(),
                watchlistSync = get<WatchlistSyncService>(),
            ).also { service ->
                get<SyncLifecycleRegistry>().lifecycle = service
            }
        }
    }
