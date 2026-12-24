package com.yoke.gainful.feature.account.login

sealed interface LoginIntent {
    data class SetUsername(val value: String) : LoginIntent

    data class SetPassword(val value: String) : LoginIntent

    data class SetInitialUsername(val value: String) : LoginIntent

    data class SelectAccount(val username: String) : LoginIntent

    data object SelectNewAccount : LoginIntent

    data object ClearUsername : LoginIntent

    data object TogglePasswordVisibility : LoginIntent

    data object Submit : LoginIntent

    data object ClearError : LoginIntent

    data object ConfirmAccountSwitch : LoginIntent

    data object KeepLocalDataAndLogin : LoginIntent

    data object CancelAccountSwitch : LoginIntent
}
