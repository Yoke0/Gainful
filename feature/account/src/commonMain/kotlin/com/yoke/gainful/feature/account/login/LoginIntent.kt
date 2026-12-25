package com.yoke.gainful.feature.account.login

sealed interface LoginIntent {
    data class SetIdentifier(val value: String) : LoginIntent

    data class SetPassword(val value: String) : LoginIntent

    data class SetInitialIdentifier(val value: String) : LoginIntent

    data class SelectAccount(val username: String) : LoginIntent

    data object SelectNewAccount : LoginIntent

    data object ClearIdentifier : LoginIntent

    data object TogglePasswordVisibility : LoginIntent

    data object Submit : LoginIntent

    data object ClearError : LoginIntent

    data object ConfirmAccountSwitch : LoginIntent

    data object KeepLocalDataAndLogin : LoginIntent

    data object CancelAccountSwitch : LoginIntent
}
