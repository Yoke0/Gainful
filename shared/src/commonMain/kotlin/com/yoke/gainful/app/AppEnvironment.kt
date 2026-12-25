package com.yoke.gainful.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.time.TimeZoneMonitor
import com.yoke.gainful.designsystem.theme.GainfulTheme
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.LocalTimeZone
import com.yoke.gainful.ui.ProvideGainLossColors
import org.koin.compose.koinInject

@Composable
internal fun AppEnvironment(content: @Composable () -> Unit) {
    val timeZoneMonitor = koinInject<TimeZoneMonitor>()
    val currentTimeZone by timeZoneMonitor.currentTimeZone.collectAsState(initial = LocalTimeZone.current)
    val settingsRepository = koinInject<AppSettingsRepository>()
    val settings by settingsRepository.appSettings.collectAsState(initial = AppSettings())
    val snackbarHostState = remember { SnackbarHostState() }

    GainfulTheme {
        CompositionLocalProvider(
            LocalSnackbarHostState provides snackbarHostState,
            LocalTimeZone provides currentTimeZone,
        ) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                ProvideGainLossColors(scheme = settings.gainLossColorScheme, content = content)
            }
        }
    }
}
