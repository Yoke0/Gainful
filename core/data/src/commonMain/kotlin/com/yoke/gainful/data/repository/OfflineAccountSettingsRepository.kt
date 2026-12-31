package com.yoke.gainful.data.repository

import com.yoke.gainful.datastore.AccountSettingsDataSource
import com.yoke.gainful.model.AccountSettings
import com.yoke.gainful.model.GainLossColorScheme
import kotlinx.coroutines.flow.Flow

class OfflineAccountSettingsRepository(
    private val dataSource: AccountSettingsDataSource,
) : AccountSettingsRepository {
    override val settings: Flow<AccountSettings> = dataSource.settings

    override suspend fun setRefreshMinutes(minutes: Int) {
        dataSource.setRefreshMinutes(minutes)
    }

    override suspend fun setOpenTime(hour: Int, minute: Int) {
        dataSource.setOpenTime(hour, minute)
    }

    override suspend fun setCloseTime(hour: Int, minute: Int) {
        dataSource.setCloseTime(hour, minute)
    }

    override suspend fun setGainLossColorScheme(scheme: GainLossColorScheme) {
        dataSource.setGainLossColorScheme(scheme)
    }

    override suspend fun setLastExportAt(epochMillis: Long) {
        dataSource.setLastExportAt(epochMillis)
    }

    override suspend fun setLastQuoteRefreshAt(epochMillis: Long) {
        dataSource.setLastQuoteRefreshAt(epochMillis)
    }
}
