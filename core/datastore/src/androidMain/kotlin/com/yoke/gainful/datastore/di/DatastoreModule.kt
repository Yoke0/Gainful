package com.yoke.gainful.datastore.di

import com.yoke.gainful.datastore.AccountDataStoreFactory
import com.yoke.gainful.datastore.AccountStateDataSource
import com.yoke.gainful.datastore.ActiveSessionDataSource
import com.yoke.gainful.datastore.DeviceDataSource
import com.yoke.gainful.datastore.ImportDataSource
import com.yoke.gainful.datastore.LegacyAccountMigrationDataSource
import com.yoke.gainful.datastore.LocalAccountsDataSource
import com.yoke.gainful.datastore.MigrationDataSource
import com.yoke.gainful.datastore.RecentAccountsDataSource
import com.yoke.gainful.datastore.SettingsDataSource
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.datastore.UserDataSource
import com.yoke.gainful.datastore.WatchlistDataSource
import com.yoke.gainful.datastore.createGainfulDataStore
import com.yoke.gainful.datastore.getDataStorePath
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val datastoreModule =
    module {
        single { createGainfulDataStore(getDataStorePath(androidContext())) }
        single { AccountDataStoreFactory(get()) }
        single { ActiveSessionDataSource(get()) }
        single { LocalAccountsDataSource(get()) }
        single { LegacyAccountMigrationDataSource(get()) }
        single { SettingsDataSource(get()) }
        single { DeviceDataSource(get()) }
        single { ImportDataSource(get()) }
        single { UserDataSource(get()) }
        single { AccountStateDataSource(get()) }
        single { RecentAccountsDataSource(get()) }
        single { SyncDataSource(get()) }
        single { MigrationDataSource(get()) }
        single { WatchlistDataSource(get()) }
    }
