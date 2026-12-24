package com.yoke.gainful.feature.account.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.yoke.gainful.feature.account.entry.AccountEntryScreen
import com.yoke.gainful.feature.account.entry.AccountEntryViewModel
import com.yoke.gainful.feature.account.login.LoginScreen
import com.yoke.gainful.feature.account.login.LoginViewModel
import com.yoke.gainful.feature.account.profile.AvatarEditorViewModel
import com.yoke.gainful.feature.account.profile.ProfileScreen
import com.yoke.gainful.feature.account.profile.ProfileViewModel
import com.yoke.gainful.feature.account.register.RegisterScreen
import com.yoke.gainful.feature.account.register.RegisterViewModel
import com.yoke.gainful.navigation.Navigator
import org.koin.compose.viewmodel.koinViewModel

fun EntryProviderScope<NavKey>.accountEntry(navigator: Navigator) {
    entry<AccountsNavKey> {
        val viewModel = koinViewModel<AccountEntryViewModel>()
        AccountEntryScreen(
            viewModel = viewModel,
            onAddAccount = { navigator.navigate(LoginNavKey) },
            onBack = { navigator.goBack() },
            onAccountEntered = { navigator.goBack() },
        )
    }
    entry<LoginNavKey> {
        val viewModel = koinViewModel<LoginViewModel>()
        LoginScreen(
            viewModel = viewModel,
            onBack = { navigator.goBack() },
            onNavigateToRegister = { navigator.navigate(RegisterNavKey) },
            onLoginSuccess = { navigator.goBack() },
        )
    }
    entry<LoginWithUsernameNavKey> { key ->
        val viewModel = koinViewModel<LoginViewModel>()
        LaunchedEffect(key.sessionExpired) {
            if (key.sessionExpired) {
                viewModel.showSessionExpired()
            }
        }
        LoginScreen(
            viewModel = viewModel,
            initialUsername = key.username,
            onBack = { navigator.goBack() },
            onNavigateToRegister = { navigator.navigate(RegisterNavKey) },
            onLoginSuccess = { navigator.goBack() },
        )
    }
    entry<RegisterNavKey> {
        val viewModel = koinViewModel<RegisterViewModel>()
        RegisterScreen(
            viewModel = viewModel,
            onBack = { navigator.goBack() },
            onNavigateToLogin = { navigator.goBack() },
            onRegisterSuccess = {
                navigator.goBack()
                navigator.goBack()
            },
        )
    }
    entry<ProfileNavKey> {
        val profileViewModel = koinViewModel<ProfileViewModel>()
        val avatarEditorViewModel = koinViewModel<AvatarEditorViewModel>()
        ProfileScreen(
            profileViewModel = profileViewModel,
            avatarEditorViewModel = avatarEditorViewModel,
            onBack = { navigator.goBack() },
            onNavigateToAccounts = { navigator.navigate(AccountsNavKey) },
        )
    }
}
