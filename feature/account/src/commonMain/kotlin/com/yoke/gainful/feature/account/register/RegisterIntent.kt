package com.yoke.gainful.feature.account.register

import com.yoke.gainful.feature.account.validation.AccountField

sealed interface RegisterIntent {
    data class SetUsername(val value: String) : RegisterIntent

    data class SetEmail(val value: String) : RegisterIntent

    data class SetPassword(val value: String) : RegisterIntent

    data class SetConfirmPassword(val value: String) : RegisterIntent

    data object TogglePasswordVisibility : RegisterIntent

    data object ToggleAgreement : RegisterIntent

    data object Submit : RegisterIntent

    data class MarkFieldTouched(val field: AccountField) : RegisterIntent

    data class SetOtp(val value: String) : RegisterIntent

    data object SubmitOtp : RegisterIntent

    data object ResendOtp : RegisterIntent

    data object BackToForm : RegisterIntent

    data object EditRegistration : RegisterIntent

    data object EnterApp : RegisterIntent

    data object ImportGuestTransactions : RegisterIntent

    data object SkipGuestImport : RegisterIntent

    data object ClearError : RegisterIntent
}
