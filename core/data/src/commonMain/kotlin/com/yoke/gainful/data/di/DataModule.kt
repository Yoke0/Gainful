package com.yoke.gainful.data.di

import com.yoke.gainful.data.account.AccountDataChecker
import com.yoke.gainful.data.account.AccountDataScopeFactory
import com.yoke.gainful.data.account.AccountDataScopeProvider
import com.yoke.gainful.data.account.AccountSessionController
import com.yoke.gainful.data.account.AccountSessionManager
import com.yoke.gainful.data.account.ActiveAccountDataManager
import com.yoke.gainful.data.account.ActiveAppSettingsRepository
import com.yoke.gainful.data.account.ActiveImportRepository
import com.yoke.gainful.data.account.ActivePnlCacheRepository
import com.yoke.gainful.data.account.ActiveSyncQueueRepository
import com.yoke.gainful.data.account.ActiveTransactionMigrationStore
import com.yoke.gainful.data.account.ActiveTransactionRepository
import com.yoke.gainful.data.account.ActiveTransactionSyncDataSource
import com.yoke.gainful.data.account.ActiveWatchlistRepository
import com.yoke.gainful.data.account.DefaultAccountDataManager
import com.yoke.gainful.data.account.DefaultTransactionMigrationStore
import com.yoke.gainful.data.account.GuestTransactionImportSource
import com.yoke.gainful.data.account.GuestTransactionImporter
import com.yoke.gainful.data.account.LegacyAccountDataMigrator
import com.yoke.gainful.data.account.MigrationDataHandler
import com.yoke.gainful.data.account.TransactionMigrationStore
import com.yoke.gainful.data.device.DefaultDeviceInfoProvider
import com.yoke.gainful.data.device.DeviceInfoProvider
import com.yoke.gainful.data.repository.AccountSessionAuth
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthRepositoryImpl
import com.yoke.gainful.data.repository.EastMoneyMarketRepository
import com.yoke.gainful.data.repository.ImportRepository
import com.yoke.gainful.data.repository.KLineCacheRepository
import com.yoke.gainful.data.repository.LocalAccountRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.OfflineAssetRepository
import com.yoke.gainful.data.repository.OfflineKLineCacheRepository
import com.yoke.gainful.data.repository.OfflineLocalAccountRepository
import com.yoke.gainful.data.repository.OfflineQuoteCacheRepository
import com.yoke.gainful.data.repository.PnlCacheRepository
import com.yoke.gainful.data.repository.QuoteCacheRepository
import com.yoke.gainful.data.repository.ServerTransactionRepository
import com.yoke.gainful.data.repository.SyncLifecycleRegistry
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionSyncRepository
import com.yoke.gainful.data.repository.TransactionWriteCoordinator
import com.yoke.gainful.data.repository.WatchlistRepository
import com.yoke.gainful.datastore.AccountStateDataSource
import com.yoke.gainful.datastore.ImportDataSource
import com.yoke.gainful.datastore.MigrationDataSource
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.datastore.TransactionSyncDataSource
import com.yoke.gainful.datastore.UserDataSource
import com.yoke.gainful.datastore.WatchlistDataSource
import com.yoke.gainful.network.server.SessionExpiryNotifier
import com.yoke.gainful.network.server.SessionTokens
import org.koin.dsl.module

val dataModule =
    module {
        single<MarketRepository> { EastMoneyMarketRepository(get()) }
        single<AssetRepository> { OfflineAssetRepository(get()) }
        single { AccountDataScopeProvider() }
        single<TransactionSyncDataSource> {
            ActiveTransactionSyncDataSource(
                provider = get<AccountDataScopeProvider>(),
            )
        }
        single<TransactionRepository> { ActiveTransactionRepository(get()) }
        single<SyncQueueRepository> { ActiveSyncQueueRepository(get()) }
        single<AppSettingsRepository> { ActiveAppSettingsRepository(get()) }
        single<LocalAccountRepository> { OfflineLocalAccountRepository(get()) }
        single<ImportRepository> { ActiveImportRepository(get()) }
        single<QuoteCacheRepository> { OfflineQuoteCacheRepository(get()) }
        single<KLineCacheRepository> { OfflineKLineCacheRepository(get(), get()) }
        single<PnlCacheRepository> { ActivePnlCacheRepository(get()) }
        single<WatchlistRepository> { ActiveWatchlistRepository(get()) }
        single<TransactionSyncRepository> { ServerTransactionRepository(get()) }
        single { TransactionWriteCoordinator() }
        single { LegacyAccountDataMigrator(get(), get()) }
        single { AccountDataScopeFactory(get(), get(), get(), get(), get()) }
        single<GuestTransactionImportSource> { GuestTransactionImporter(get(), get()) }
        single<TransactionMigrationStore> { ActiveTransactionMigrationStore(get()) }
        single<MigrationDataHandler> { get<TransactionMigrationStore>() }
        single { ActiveAccountDataManager(get()) }
        single<AccountDataChecker> { get<ActiveAccountDataManager>() }
        single {
            DefaultAccountDataManager(
                transactionDao = get(),
                syncQueueDao = get(),
                pnlCacheDao = get(),
                watchlistDataSource = get<WatchlistDataSource>(),
                importDataSource = get<ImportDataSource>(),
                syncDataSource = get<SyncDataSource>(),
                accountStateDataSource = get<AccountStateDataSource>(),
                migrationDataHandler =
                    DefaultTransactionMigrationStore(
                        get(),
                        get<MigrationDataSource>(),
                    ),
            )
        }
        single { SyncLifecycleRegistry() }
        single<DeviceInfoProvider> { DefaultDeviceInfoProvider(get(), get()) }
        single<AuthRepository> {
            AuthRepositoryImpl(
                publicApi = get(),
                authenticatedApi = get(),
                sessionTokens = get<SessionTokens>(),
                sessionExpiryNotifier = get<SessionExpiryNotifier>(),
                userDataSource = get<UserDataSource>(),
                accountStateDataSource = get<AccountStateDataSource>(),
                accountDataChecker = get<DefaultAccountDataManager>(),
                syncLifecycleRegistry = get<SyncLifecycleRegistry>(),
                deviceInfoProvider = get(),
                localAccountRepository = get(),
                avatarStore = get(),
            )
        }
        single<AccountSessionAuth> { get<AuthRepository>() as AccountSessionAuth }
        single {
            AccountSessionManager(
                auth = get(),
                localAccounts = get(),
                activeSession = get(),
                scopeFactory = get(),
                scopeProvider = get(),
                avatarStore = get(),
            )
        }
        single<AccountSessionController> { get<AccountSessionManager>() }
    }
