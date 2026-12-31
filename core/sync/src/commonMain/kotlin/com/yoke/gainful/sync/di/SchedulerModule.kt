package com.yoke.gainful.sync.di

import com.yoke.gainful.data.account.AccountDataScopeProvider
import com.yoke.gainful.data.account.TransactionMigrationStore
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.SyncLifecycleRegistry
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.SyncRequestSink
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionWriteCoordinator
import com.yoke.gainful.datastore.TransactionSyncDataSource
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.domain.usecase.quote.GetQuoteUniverseUseCase
import com.yoke.gainful.network.server.WatchlistApi
import com.yoke.gainful.sync.KLineFetchService
import com.yoke.gainful.sync.PushConnectionStateHolder
import com.yoke.gainful.sync.StockPriceFetchService
import com.yoke.gainful.sync.SyncCoordinator
import com.yoke.gainful.sync.SyncMetrics
import com.yoke.gainful.sync.SyncPushService
import com.yoke.gainful.sync.SyncScheduler
import com.yoke.gainful.sync.SyncStatusService
import com.yoke.gainful.sync.TransactionSyncEngine
import com.yoke.gainful.sync.TransactionSyncService
import com.yoke.gainful.sync.WatchlistSyncEngine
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
                appSettingsRepository = get<AppSettingsRepository>(),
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
        single<TransactionSyncEngine> { get<TransactionSyncService>() }
        single {
            WatchlistSyncService(
                watchlistApi = get<WatchlistApi>(),
                authRepository = get<AuthRepository>(),
                scopeProvider = get<AccountDataScopeProvider>(),
            )
        }
        single<WatchlistSyncEngine> { get<WatchlistSyncService>() }
        single { PushConnectionStateHolder() }
        single { SyncMetrics() }
        single {
            SyncScheduler(
                transactionSync = get(),
                watchlistSync = get(),
                authRepository = get(),
                scopeProvider = get<AccountDataScopeProvider>(),
                syncQueueRepository = get<SyncQueueRepository>(),
                pushState = get<PushConnectionStateHolder>().state,
                metrics = get(),
            )
        }
        single<SyncRequestSink> { get<SyncScheduler>() }
        single {
            SyncPushService(
                pushClient = get(),
                authRepository = get(),
                scheduler = get<SyncScheduler>(),
                stateHolder = get<PushConnectionStateHolder>(),
                metrics = get(),
            )
        }
        single {
            SyncStatusService(
                authState = get<AuthRepository>().authState,
                scopeProvider = get<AccountDataScopeProvider>(),
                syncQueueRepository = get(),
                transactionSyncDataSource = get<TransactionSyncDataSource>(),
                pushState = get<PushConnectionStateHolder>().state,
                metrics = get(),
            )
        }
        single {
            SyncCoordinator(
                transactionSync = get<TransactionSyncService>(),
                watchlistSync = get<WatchlistSyncService>(),
                scheduler = get<SyncScheduler>(),
                pushSync = get<SyncPushService>(),
            ).also { service ->
                get<SyncLifecycleRegistry>().lifecycle = service
            }
        }
    }
