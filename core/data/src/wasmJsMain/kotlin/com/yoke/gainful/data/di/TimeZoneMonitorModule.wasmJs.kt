package com.yoke.gainful.data.di

import com.yoke.gainful.data.time.TimeZoneMonitor
import com.yoke.gainful.data.time.WebTimeZoneMonitor
import org.koin.dsl.module

val timeZoneMonitorModule =
    module {
        single<TimeZoneMonitor> { WebTimeZoneMonitor() }
    }
