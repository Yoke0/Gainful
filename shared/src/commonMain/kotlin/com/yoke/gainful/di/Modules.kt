package com.yoke.gainful.di

import com.yoke.gainful.common.time.SystemTimeProvider
import com.yoke.gainful.common.time.TimeProvider
import com.yoke.gainful.data.di.dataModule
import com.yoke.gainful.domain.di.domainModule
import com.yoke.gainful.feature.account.di.accountViewModelModule
import com.yoke.gainful.feature.dashboard.di.dashboardViewModelModule
import com.yoke.gainful.feature.holdings.di.holdingsViewModelModule
import com.yoke.gainful.feature.settings.di.settingsViewModelModule
import com.yoke.gainful.feature.transactions.di.transactionsViewModelModule
import com.yoke.gainful.feature.watchlist.di.watchlistViewModelModule
import com.yoke.gainful.navigation.navigationModule
import com.yoke.gainful.network.di.networkModule
import com.yoke.gainful.sync.di.syncModule
import com.yoke.gainful.widget.di.widgetModule
import org.koin.core.module.Module
import org.koin.dsl.module

private val timeModule =
    module {
        single<TimeProvider> { SystemTimeProvider }
    }

fun allModules(): List<Module> =
    platformModules +
        listOf(
            timeModule,
            networkModule,
            dataModule,
            domainModule,
            syncModule,
            widgetModule,
            navigationModule,
            dashboardViewModelModule,
            transactionsViewModelModule,
            holdingsViewModelModule,
            watchlistViewModelModule,
            settingsViewModelModule,
            accountViewModelModule,
        )
