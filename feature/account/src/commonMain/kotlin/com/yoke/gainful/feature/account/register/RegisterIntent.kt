package com.yoke.gainful.feature.account.register

sealed interface RegisterIntent {
    data class SetUsername(val value: String) : RegisterIntent

    data class SetEmail(val value: String) : RegisterIntent

    data class SetPassword(val value: String) : RegisterIntent

    data class SetConfirmPassword(val value: String) : RegisterIntent

    data object TogglePasswordVisibility : RegisterIntent

    data object ToggleAgreement : RegisterIntent

    data object Submit : RegisterIntent

    data class SetOtp(val value: String) : RegisterIntent

    data object SubmitOtp : RegisterIntent

    data object ResendOtp : RegisterIntent

    data object BackToForm : RegisterIntent

    data object EditRegistration : RegisterIntent

    data object EnterApp : RegisterIntent

    data object ClearError : RegisterIntent

    data object ConfirmAccountSwitch : RegisterIntent

    data object KeepLocalDataAndLogin : RegisterIntent

    data object CancelAccountSwitch : RegisterIntent
}
