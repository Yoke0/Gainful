package com.yoke.gainful.datastore

import com.yoke.gainful.model.AccountSettings
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.proto.AccountSettingsProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class AccountSettingsDataSource(
    private val accountDataStore: AccountDataStore,
) {
    val settings: Flow<AccountSettings> =
        accountDataStore.data.map { data ->
            data.settings.toAccountSettings()
        }

    suspend fun getSettings(): AccountSettings = settings.first()

    suspend fun setRefreshMinutes(minutes: Int) {
        updateSettings { it.copy(refresh_minutes = minutes) }
    }

    suspend fun setOpenTime(
        hour: Int,
        minute: Int,
    ) {
        updateSettings { it.copy(open_hour = hour, open_minute = minute) }
    }

    suspend fun setCloseTime(
        hour: Int,
        minute: Int,
    ) {
        updateSettings { it.copy(close_hour = hour, close_minute = minute) }
    }

    suspend fun setGainLossColorScheme(scheme: GainLossColorScheme) {
        updateSettings { it.copy(gain_loss_color_scheme = scheme.ordinal) }
    }

    suspend fun setLastExportAt(epochMillis: Long) {
        updateSettings { it.copy(last_export_at = epochMillis) }
    }

    suspend fun setLastQuoteRefreshAt(epochMillis: Long) {
        updateSettings { it.copy(last_quote_refresh_at = epochMillis) }
    }

    private suspend fun updateSettings(transform: (AccountSettingsProto) -> AccountSettingsProto) {
        accountDataStore.update { data ->
            data.copy(settings = transform(data.settings ?: AccountSettingsProto()))
        }
    }

    private fun AccountSettingsProto?.toAccountSettings(): AccountSettings {
        val defaults = AccountSettings()
        val config = this ?: AccountSettingsProto()
        return AccountSettings(
            refreshMinutes = config.refresh_minutes.ifZero { defaults.refreshMinutes },
            openHour = config.open_hour ?: defaults.openHour,
            openMinute = config.open_minute ?: defaults.openMinute,
            closeHour = config.close_hour ?: defaults.closeHour,
            closeMinute = config.close_minute ?: defaults.closeMinute,
            gainLossColorScheme =
                GainLossColorScheme.entries.getOrElse(config.gain_loss_color_scheme) {
                    defaults.gainLossColorScheme
                },
            lastExportAt = config.last_export_at,
            lastQuoteRefreshAt = config.last_quote_refresh_at,
        )
    }

    private fun Int.ifZero(default: () -> Int): Int = if (this == 0) default() else this
}
