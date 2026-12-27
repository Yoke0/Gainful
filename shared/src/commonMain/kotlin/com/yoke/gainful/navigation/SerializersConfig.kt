package com.yoke.gainful.navigation

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import com.yoke.gainful.feature.account.navigation.AccountSecurityNavKey
import com.yoke.gainful.feature.account.navigation.ChangeEmailNavKey
import com.yoke.gainful.feature.account.navigation.ChangePasswordNavKey
import com.yoke.gainful.feature.account.navigation.ForgotPasswordNavKey
import com.yoke.gainful.feature.account.navigation.LoginNavKey
import com.yoke.gainful.feature.account.navigation.LoginWithIdentifierNavKey
import com.yoke.gainful.feature.account.navigation.ProfileNavKey
import com.yoke.gainful.feature.account.navigation.RegisterNavKey
import com.yoke.gainful.feature.account.navigation.VerifyEmailNavKey
import com.yoke.gainful.feature.dashboard.navigation.DashboardNavKey
import com.yoke.gainful.feature.holdings.navigation.HoldingsNavKey
import com.yoke.gainful.feature.holdings.navigation.StockDetailNavKey
import com.yoke.gainful.feature.legal.navigation.LegalDocumentNavKey
import com.yoke.gainful.feature.settings.navigation.SettingsNavKey
import com.yoke.gainful.feature.transactions.navigation.AddTransactionNavKey
import com.yoke.gainful.feature.transactions.navigation.TransactionsNavKey
import com.yoke.gainful.feature.watchlist.navigation.WatchlistNavKey
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

val serializersConfig =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) {
                    subclass(DashboardNavKey::class, DashboardNavKey.serializer())
                    subclass(WatchlistNavKey::class, WatchlistNavKey.serializer())
                    subclass(TransactionsNavKey::class, TransactionsNavKey.serializer())
                    subclass(HoldingsNavKey::class, HoldingsNavKey.serializer())
                    subclass(SettingsNavKey::class, SettingsNavKey.serializer())
                    subclass(AddTransactionNavKey::class, AddTransactionNavKey.serializer())
                    subclass(StockDetailNavKey::class, StockDetailNavKey.serializer())
                    subclass(LoginNavKey::class, LoginNavKey.serializer())
                    subclass(LoginWithIdentifierNavKey::class, LoginWithIdentifierNavKey.serializer())
                    subclass(RegisterNavKey::class, RegisterNavKey.serializer())
                    subclass(ProfileNavKey::class, ProfileNavKey.serializer())
                    subclass(AccountSecurityNavKey::class, AccountSecurityNavKey.serializer())
                    subclass(ChangePasswordNavKey::class, ChangePasswordNavKey.serializer())
                    subclass(ForgotPasswordNavKey::class, ForgotPasswordNavKey.serializer())
                    subclass(ChangeEmailNavKey::class, ChangeEmailNavKey.serializer())
                    subclass(VerifyEmailNavKey::class, VerifyEmailNavKey.serializer())
                    subclass(LegalDocumentNavKey::class, LegalDocumentNavKey.serializer())
                }
            }
    }
