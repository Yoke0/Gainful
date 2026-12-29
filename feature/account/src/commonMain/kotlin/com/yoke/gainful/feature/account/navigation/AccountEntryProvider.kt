package com.yoke.gainful.feature.account.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.yoke.gainful.feature.account.entry.AccountEntryViewModel
import com.yoke.gainful.feature.account.login.LoginScreen
import com.yoke.gainful.feature.account.login.LoginViewModel
import com.yoke.gainful.feature.account.profile.AvatarEditorViewModel
import com.yoke.gainful.feature.account.profile.AvatarHistoryViewModel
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
import com.yoke.gainful.feature.legal.navigation.LegalDocumentNavKey
import com.yoke.gainful.navigation.Navigator
import org.koin.compose.viewmodel.koinViewModel

fun EntryProviderScope<NavKey>.accountEntry(navigator: Navigator) {
    entry<LoginNavKey> { key ->
        val viewModel = koinViewModel<LoginViewModel>()
        LoginScreen(
            viewModel = viewModel,
            onBack = { navigator.goBack() },
            onNavigateToRegister = { navigator.navigate(RegisterNavKey(key.mode)) },
            onNavigateToForgotPassword = { initialEmail ->
                navigator.navigate(
                    ForgotPasswordNavKey(
                        initialEmail = initialEmail.orEmpty(),
                        mode = key.mode,
                    ),
                )
            },
            onLoginSuccess = { navigator.goBack() },
            mode = key.mode,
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
            onNavigateToRegister = { navigator.navigate(RegisterNavKey(key.mode)) },
            onNavigateToForgotPassword = { initialEmail ->
                navigator.navigate(
                    ForgotPasswordNavKey(
                        initialEmail = initialEmail.orEmpty(),
                        exitRegistration = key.exitRegistration,
                        mode = key.mode,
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
            mode = key.mode,
        )
    }
    entry<RegisterNavKey> { key ->
        val viewModel = koinViewModel<RegisterViewModel>()
        RegisterScreen(
            viewModel = viewModel,
            onBack = { navigator.goBack() },
            onNavigateToLogin = { identifier ->
                if (identifier != null) {
                    navigator.navigate(
                        LoginWithIdentifierNavKey(
                            identifier,
                            exitRegistration = true,
                            mode = key.mode,
                        ),
                    )
                } else {
                    navigator.goBack()
                }
            },
            onNavigateToForgotPassword = { email ->
                navigator.navigate(
                    ForgotPasswordNavKey(
                        initialEmail = email,
                        exitRegistration = true,
                        mode = key.mode,
                    ),
                )
            },
            onReturnToCurrentAccount = {
                navigator.resetSubStackTo(navigator.state.currentTopLevelKey)
            },
            onNavigateToLegal = { navigator.navigate(LegalDocumentNavKey(it)) },
            onRegisterSuccess = {},
        )
    }
    entry<ProfileNavKey> {
        val profileViewModel = koinViewModel<ProfileViewModel>()
        val avatarEditorViewModel = koinViewModel<AvatarEditorViewModel>()
        val avatarHistoryViewModel = koinViewModel<AvatarHistoryViewModel>()
        val accountEntryViewModel = koinViewModel<AccountEntryViewModel>()
        ProfileScreen(
            profileViewModel = profileViewModel,
            avatarEditorViewModel = avatarEditorViewModel,
            avatarHistoryViewModel = avatarHistoryViewModel,
            accountEntryViewModel = accountEntryViewModel,
            onBack = { navigator.goBack() },
            onAddAccount = { navigator.navigate(LoginNavKey(LoginEntryMode.AddAccount)) },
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
                        mode = key.mode,
                    ),
                )
            },
            onDone = { email ->
                navigator.resetSubStackTo(
                    LoginWithIdentifierNavKey(
                        identifier = email,
                        exitRegistration = key.exitRegistration,
                        mode = key.mode,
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
