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
import com.yoke.gainful.feature.account.security.AccountSecurityScreen
import com.yoke.gainful.feature.account.security.AccountSecurityViewModel
import com.yoke.gainful.feature.account.security.ChangeEmailScreen
import com.yoke.gainful.feature.account.security.ChangeEmailViewModel
import com.yoke.gainful.feature.account.security.ChangePasswordScreen
import com.yoke.gainful.feature.account.security.ChangePasswordViewModel
import com.yoke.gainful.feature.account.security.ForgotPasswordScreen
import com.yoke.gainful.feature.account.security.ForgotPasswordViewModel
import com.yoke.gainful.feature.account.security.VerifyEmailScreen
import com.yoke.gainful.feature.account.security.VerifyEmailViewModel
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
            onNavigateToForgotPassword = { initialEmail ->
                navigator.navigate(ForgotPasswordNavKey(initialEmail = initialEmail.orEmpty()))
            },
            onLoginSuccess = { navigator.goBack() },
        )
    }
    entry<LoginWithIdentifierNavKey> { key ->
        val viewModel = koinViewModel<LoginViewModel>()
        LaunchedEffect(key.sessionExpired) {
            if (key.sessionExpired) {
                viewModel.showSessionExpired()
            }
        }
        LoginScreen(
            viewModel = viewModel,
            initialIdentifier = key.identifier,
            onBack = { navigator.goBack() },
            onNavigateToRegister = { navigator.navigate(RegisterNavKey) },
            onNavigateToForgotPassword = { initialEmail ->
                navigator.navigate(
                    ForgotPasswordNavKey(
                        initialEmail = initialEmail.orEmpty(),
                        exitRegistration = key.exitRegistration,
                    ),
                )
            },
            onLoginSuccess = {
                if (key.exitRegistration) {
                    navigator.resetSubStackTo(navigator.state.currentTopLevelKey)
                } else {
                    navigator.goBack()
                }
            },
        )
    }
    entry<RegisterNavKey> {
        val viewModel = koinViewModel<RegisterViewModel>()
        RegisterScreen(
            viewModel = viewModel,
            onBack = { navigator.goBack() },
            onNavigateToLogin = { identifier ->
                if (identifier != null) {
                    navigator.navigate(LoginWithIdentifierNavKey(identifier, exitRegistration = true))
                } else {
                    navigator.goBack()
                }
            },
            onNavigateToForgotPassword = { email ->
                navigator.navigate(ForgotPasswordNavKey(initialEmail = email, exitRegistration = true))
            },
            onReturnToCurrentAccount = {
                navigator.resetSubStackTo(navigator.state.currentTopLevelKey)
            },
            onRegisterSuccess = {},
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
            onNavigateToAccountSecurity = { navigator.navigate(AccountSecurityNavKey) },
        )
    }
    entry<AccountSecurityNavKey> {
        val viewModel = koinViewModel<AccountSecurityViewModel>()
        AccountSecurityScreen(
            viewModel = viewModel,
            onBack = { navigator.goBack() },
            onChangeEmail = { navigator.navigate(ChangeEmailNavKey) },
            onChangePassword = { navigator.navigate(ChangePasswordNavKey) },
            onVerifyEmail = { navigator.navigate(VerifyEmailNavKey) },
        )
    }
    entry<ChangePasswordNavKey> {
        val viewModel = koinViewModel<ChangePasswordViewModel>()
        ChangePasswordScreen(
            viewModel = viewModel,
            onBack = { navigator.goBack() },
            onComplete = { navigator.goBack() },
        )
    }
    entry<ForgotPasswordNavKey> { key ->
        val viewModel = koinViewModel<ForgotPasswordViewModel>()
        ForgotPasswordScreen(
            viewModel = viewModel,
            initialEmail = key.initialEmail,
            onBack = { navigator.goBack() },
            onNavigateToLogin = { email ->
                navigator.navigate(
                    LoginWithIdentifierNavKey(
                        identifier = email,
                        exitRegistration = key.exitRegistration,
                    ),
                )
            },
            onDone = { email ->
                navigator.resetSubStackTo(
                    LoginWithIdentifierNavKey(
                        identifier = email,
                        exitRegistration = key.exitRegistration,
                    ),
                )
            },
        )
    }
    entry<ChangeEmailNavKey> {
        val viewModel = koinViewModel<ChangeEmailViewModel>()
        ChangeEmailScreen(
            viewModel = viewModel,
            onBack = { navigator.goBack() },
            onComplete = { navigator.goBack() },
        )
    }
    entry<VerifyEmailNavKey> {
        val viewModel = koinViewModel<VerifyEmailViewModel>()
        VerifyEmailScreen(
            viewModel = viewModel,
            onBack = { navigator.goBack() },
            onDone = { navigator.goBack() },
        )
    }
}
