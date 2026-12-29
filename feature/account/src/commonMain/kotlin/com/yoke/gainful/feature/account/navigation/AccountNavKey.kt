package com.yoke.gainful.feature.account.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
enum class LoginEntryMode {
    SignIn,
    AddAccount,
}

@Serializable
data class LoginNavKey(
    val mode: LoginEntryMode = LoginEntryMode.SignIn,
) : NavKey

@Serializable
data class RegisterNavKey(
    val mode: LoginEntryMode = LoginEntryMode.SignIn,
) : NavKey

@Serializable
data object ProfileNavKey : NavKey

@Serializable
data object AccountSecurityNavKey : NavKey

@Serializable
data object ChangePasswordNavKey : NavKey

@Serializable
data class ForgotPasswordNavKey(
    val initialEmail: String = "",
    val exitRegistration: Boolean = false,
    val mode: LoginEntryMode = LoginEntryMode.SignIn,
) : NavKey

@Serializable
data object ChangeEmailNavKey : NavKey

@Serializable
data object VerifyEmailNavKey : NavKey

@Serializable
data class LoginWithIdentifierNavKey(
    val identifier: String,
    val sessionExpired: Boolean = false,
    val exitRegistration: Boolean = false,
    val mode: LoginEntryMode = LoginEntryMode.SignIn,
) : NavKey
