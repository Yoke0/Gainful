package com.yoke.gainful.database.di

import com.yoke.gainful.database.GainfulDatabase
import com.yoke.gainful.database.createDatabase
import com.yoke.gainful.database.createWebDatabaseDriver
import com.yoke.gainful.database.getDatabaseBuilder
import org.koin.dsl.module

val databaseModule =
    module {
        single {
            createDatabase(
                getDatabaseBuilder()
                    .setDriver(createWebDatabaseDriver()),
            )
        }
        single { get<GainfulDatabase>().assetDao() }
        single { get<GainfulDatabase>().transactionDao() }
        single { get<GainfulDatabase>().quoteSnapshotDao() }
        single { get<GainfulDatabase>().kLineCacheDao() }
        single { get<GainfulDatabase>().kLineCacheMetaDao() }
        single { get<GainfulDatabase>().pnlCacheDao() }
        single { get<GainfulDatabase>().syncQueueDao() }
        single { get<GainfulDatabase>().transactionMigrationDao() }
        single { get<GainfulDatabase>().legacyAccountMigrationDao() }
    }
