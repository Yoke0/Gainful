package com.yoke.gainful.data.repository

import com.yoke.gainful.model.AccountSettings
import com.yoke.gainful.model.GainLossColorScheme
import kotlinx.coroutines.flow.Flow

interface AccountSettingsRepository {
    val settings: Flow<AccountSettings>

    suspend fun setRefreshMinutes(minutes: Int)

    suspend fun setOpenTime(hour: Int, minute: Int)

    suspend fun setCloseTime(hour: Int, minute: Int)

    suspend fun setGainLossColorScheme(scheme: GainLossColorScheme)

    suspend fun setLastExportAt(epochMillis: Long)

    suspend fun setLastQuoteRefreshAt(epochMillis: Long)
}
