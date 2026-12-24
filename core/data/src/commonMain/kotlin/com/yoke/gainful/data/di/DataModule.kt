package com.yoke.gainful.data.di

import com.yoke.gainful.data.account.AccountDataChecker
import com.yoke.gainful.data.account.AccountDataCleaner
import com.yoke.gainful.data.account.DefaultAccountDataManager
import com.yoke.gainful.data.account.DefaultTransactionMigrationStore
import com.yoke.gainful.data.account.MigrationDataHandler
import com.yoke.gainful.data.account.TransactionMigrationStore
import com.yoke.gainful.data.device.DefaultDeviceInfoProvider
import com.yoke.gainful.data.device.DeviceInfoProvider
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthRepositoryImpl
import com.yoke.gainful.data.repository.EastMoneyMarketRepository
import com.yoke.gainful.data.repository.ImportRepository
import com.yoke.gainful.data.repository.KLineCacheRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.OfflineAppSettingsRepository
import com.yoke.gainful.data.repository.OfflineAssetRepository
import com.yoke.gainful.data.repository.OfflineImportRepository
import com.yoke.gainful.data.repository.OfflineKLineCacheRepository
import com.yoke.gainful.data.repository.OfflinePnlCacheRepository
import com.yoke.gainful.data.repository.OfflineQuoteCacheRepository
import com.yoke.gainful.data.repository.OfflineSyncQueueRepository
import com.yoke.gainful.data.repository.OfflineTransactionRepository
import com.yoke.gainful.data.repository.OfflineWatchlistRepository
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
import com.yoke.gainful.datastore.RecentAccountsDataSource
import com.yoke.gainful.datastore.SettingsDataSource
import com.yoke.gainful.datastore.UserDataSource
import com.yoke.gainful.datastore.WatchlistDataSource
import com.yoke.gainful.network.server.SessionExpiryNotifier
import com.yoke.gainful.network.server.SessionTokens
import org.koin.dsl.module

val dataModule =
    module {
        single<MarketRepository> { EastMoneyMarketRepository(get()) }
        single<AssetRepository> { OfflineAssetRepository(get()) }
        single<TransactionRepository> { OfflineTransactionRepository(get()) }
        single<SyncQueueRepository> { OfflineSyncQueueRepository(get()) }
        single<AppSettingsRepository> { OfflineAppSettingsRepository(get<SettingsDataSource>()) }
        single<ImportRepository> { OfflineImportRepository(get<ImportDataSource>()) }
        single<QuoteCacheRepository> { OfflineQuoteCacheRepository(get()) }
        single<KLineCacheRepository> { OfflineKLineCacheRepository(get(), get()) }
        single<PnlCacheRepository> { OfflinePnlCacheRepository(get()) }
        single<WatchlistRepository> { OfflineWatchlistRepository(get<WatchlistDataSource>()) }
        single<TransactionSyncRepository> { ServerTransactionRepository(get()) }
        single { TransactionWriteCoordinator() }
        single<TransactionMigrationStore> { DefaultTransactionMigrationStore(get(), get()) }
        single<MigrationDataHandler> { get<TransactionMigrationStore>() }
        single {
            DefaultAccountDataManager(
                transactionDao = get(),
                syncQueueDao = get(),
                pnlCacheDao = get(),
                watchlistDataSource = get(),
                importDataSource = get(),
                syncDataSource = get(),
                accountStateDataSource = get(),
                migrationDataHandler = get(),
            )
        }
        single<AccountDataChecker> { get<DefaultAccountDataManager>() }
        single<AccountDataCleaner> { get<DefaultAccountDataManager>() }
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
                recentAccountsDataSource = get<RecentAccountsDataSource>(),
                accountDataChecker = get<AccountDataChecker>(),
                accountDataCleaner = get<AccountDataCleaner>(),
                syncLifecycleRegistry = get<SyncLifecycleRegistry>(),
                deviceInfoProvider = get(),
            )
        }
    }
