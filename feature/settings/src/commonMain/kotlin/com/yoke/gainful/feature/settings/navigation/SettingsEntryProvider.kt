package com.yoke.gainful.feature.settings.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.yoke.gainful.feature.settings.import.ImportViewModel
import com.yoke.gainful.feature.settings.overview.SettingsScreen
import com.yoke.gainful.feature.settings.overview.SettingsViewModel
import org.koin.compose.viewmodel.koinViewModel

fun EntryProviderScope<NavKey>.settingsEntry(
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToAccounts: () -> Unit = {},
) {
    entry<SettingsNavKey> {
        val viewModel = koinViewModel<SettingsViewModel>()
        val importViewModel = koinViewModel<ImportViewModel>()
        SettingsScreen(
            viewModel = viewModel,
            importViewModel = importViewModel,
            onNavigateToTransactions = onNavigateToTransactions,
            onNavigateToLogin = onNavigateToLogin,
            onNavigateToProfile = onNavigateToProfile,
            onNavigateToAccounts = onNavigateToAccounts,
        )
    }
}
