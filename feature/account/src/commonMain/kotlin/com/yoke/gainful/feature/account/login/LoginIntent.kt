package com.yoke.gainful.feature.account.login

import com.yoke.gainful.feature.account.validation.AccountField

sealed interface LoginIntent {
    data class SetIdentifier(val value: String) : LoginIntent

    data class SetPassword(val value: String) : LoginIntent

    data class SetInitialIdentifier(val value: String) : LoginIntent

    data class SelectAccount(val username: String) : LoginIntent

    data object SelectNewAccount : LoginIntent

    data object ClearIdentifier : LoginIntent

    data object TogglePasswordVisibility : LoginIntent

    data object Submit : LoginIntent

    data class MarkFieldTouched(val field: AccountField) : LoginIntent

    data object ClearError : LoginIntent
}
