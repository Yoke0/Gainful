package com.yoke.gainful.feature.account.di

import com.yoke.gainful.feature.account.entry.AccountEntryViewModel
import com.yoke.gainful.feature.account.login.LoginViewModel
import com.yoke.gainful.feature.account.navigation.AuthEntryCoordinator
import com.yoke.gainful.feature.account.profile.AvatarEditorViewModel
import com.yoke.gainful.feature.account.profile.AvatarHistoryViewModel
import com.yoke.gainful.feature.account.profile.ProfileViewModel
import com.yoke.gainful.feature.account.register.RegisterViewModel
import com.yoke.gainful.feature.account.security.AccountSecurityViewModel
import com.yoke.gainful.feature.account.security.ChangeEmailViewModel
import com.yoke.gainful.feature.account.security.ChangePasswordViewModel
import com.yoke.gainful.feature.account.security.ForgotPasswordViewModel
import com.yoke.gainful.feature.account.security.VerifyEmailViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val accountViewModelModule =
    module {
        single { AuthEntryCoordinator() }
        viewModel {
            LoginViewModel(
                authRepository = get(),
                accountSessionController = get(),
                localAccountRepository = get(),
            )
        }
        viewModel { AccountEntryViewModel(get(), get()) }
        viewModel { RegisterViewModel(get(), get(), get()) }
        viewModel { ProfileViewModel(get(), get(), get()) }
        viewModel { AccountSecurityViewModel(get()) }
        viewModel { ChangePasswordViewModel(get()) }
        viewModel { ForgotPasswordViewModel(get(), get(), get()) }
        viewModel { ChangeEmailViewModel(get()) }
        viewModel { VerifyEmailViewModel(get()) }
        viewModel { AvatarEditorViewModel(get()) }
        viewModel { AvatarHistoryViewModel(get()) }
    }
