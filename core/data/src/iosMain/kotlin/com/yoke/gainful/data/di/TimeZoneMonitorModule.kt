package com.yoke.gainful.data.di

import com.yoke.gainful.data.time.IosTimeZoneMonitor
import com.yoke.gainful.data.time.TimeZoneMonitor
import org.koin.dsl.module

val timeZoneMonitorModule =
    module {
        single<TimeZoneMonitor> { IosTimeZoneMonitor() }
    }
