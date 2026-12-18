package com.yoke.gainful.di

import com.yoke.gainful.data.time.TimeZoneMonitor
import com.yoke.gainful.database.di.databaseModule
import com.yoke.gainful.datastore.di.datastoreModule
import com.yoke.gainful.ksafe.di.ksafeModule
import com.yoke.gainful.time.IosTimeZoneMonitor
import org.koin.core.module.Module
import org.koin.dsl.module

private val timeZoneMonitorModule =
    module {
        single<TimeZoneMonitor> { IosTimeZoneMonitor() }
    }

actual val platformModules: List<Module> =
    listOf(ksafeModule, databaseModule, datastoreModule, timeZoneMonitorModule)
