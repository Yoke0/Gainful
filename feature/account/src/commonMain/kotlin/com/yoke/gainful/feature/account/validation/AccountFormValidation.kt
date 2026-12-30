package com.yoke.gainful.feature.account.validation

import com.yoke.gainful.api.rest.AccountRules

enum class AccountField {
    Identifier,
    Username,
    Email,
    Password,
    CurrentPassword,
    NewPassword,
    ConfirmPassword,
    Agreement,
}

sealed interface AccountFieldError {
    data object Required : AccountFieldError

    data object UsernameInvalid : AccountFieldError

    data object EmailInvalid : AccountFieldError

    data object EmailSameAsCurrent : AccountFieldError

    data object PasswordTooShort : AccountFieldError

    data object PasswordTooLong : AccountFieldError

    data object PasswordSameAsCurrent : AccountFieldError

    data object PasswordMismatch : AccountFieldError
}

object AccountFormValidation {
    const val OTP_CODE_LENGTH = 6

    fun loginIdentifier(value: String): AccountFieldError? =
        if (value.isBlank()) {
            AccountFieldError.Required
        } else {
            null
        }

    fun loginPassword(value: String): AccountFieldError? =
        when {
            value.isEmpty() -> AccountFieldError.Required
            !AccountRules.isValidLoginPassword(value) -> AccountFieldError.PasswordTooLong
            else -> null
        }

    fun registrationUsername(value: String): AccountFieldError? =
        when {
            value.isBlank() -> AccountFieldError.Required
            !AccountRules.isValidRegistrationUsername(value) -> AccountFieldError.UsernameInvalid
            else -> null
        }

    fun email(value: String): AccountFieldError? =
        when {
            value.isBlank() -> AccountFieldError.Required
            !AccountRules.isValidEmail(value) -> AccountFieldError.EmailInvalid
            else -> null
        }

    fun newEmail(value: String, currentEmail: String): AccountFieldError? =
        email(value) ?: if (
            currentEmail.isNotBlank() &&
            AccountRules.normalizeEmail(value) == AccountRules.normalizeEmail(currentEmail)
        ) {
            AccountFieldError.EmailSameAsCurrent
        } else {
            null
        }

    fun currentPassword(value: String): AccountFieldError? = loginPassword(value)

    fun newPassword(value: String): AccountFieldError? =
        when {
            value.length < AccountRules.PASSWORD_MIN_LENGTH -> AccountFieldError.PasswordTooShort
            value.length > AccountRules.PASSWORD_MAX_LENGTH -> AccountFieldError.PasswordTooLong
            else -> null
        }

    fun newPasswordForChange(value: String, currentPassword: String): AccountFieldError? =
        newPassword(value) ?: if (currentPassword.isNotEmpty() && value == currentPassword) {
            AccountFieldError.PasswordSameAsCurrent
        } else {
            null
        }

    fun confirmPassword(password: String, confirmation: String): AccountFieldError? =
        when {
            password.isEmpty() && confirmation.isEmpty() -> null
            confirmation.isEmpty() -> AccountFieldError.Required
            password != confirmation -> AccountFieldError.PasswordMismatch
            else -> null
        }

    fun agreement(agreed: Boolean): AccountFieldError? = if (agreed) null else AccountFieldError.Required
}
