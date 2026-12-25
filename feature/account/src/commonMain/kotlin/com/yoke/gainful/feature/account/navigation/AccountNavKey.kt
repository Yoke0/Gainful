package com.yoke.gainful.feature.account.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object LoginNavKey : NavKey

@Serializable
data object RegisterNavKey : NavKey

@Serializable
data object ProfileNavKey : NavKey

@Serializable
data object AccountsNavKey : NavKey

@Serializable
data object AccountSecurityNavKey : NavKey

@Serializable
data object ChangePasswordNavKey : NavKey

@Serializable
data object ForgotPasswordNavKey : NavKey

@Serializable
data object ChangeEmailNavKey : NavKey

@Serializable
data object VerifyEmailNavKey : NavKey

@Serializable
data class LoginWithUsernameNavKey(val username: String, val sessionExpired: Boolean = false) : NavKey
