package com.yoke.gainful.server.infra.util

import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.server.infra.http.ValidationException

object UserValidation {
    fun normalizeUsername(value: String): String = AccountRules.normalizeUsername(value)

    fun normalizeEmail(value: String): String = AccountRules.normalizeEmail(value)

    fun validateRegistrationUsername(value: String) {
        if (value.length !in AccountRules.USERNAME_MIN_LENGTH..AccountRules.USERNAME_MAX_LENGTH) {
            throw ValidationException(
                "Username must be ${AccountRules.USERNAME_MIN_LENGTH}-${AccountRules.USERNAME_MAX_LENGTH} characters",
            )
        }
        if (!value.all(AccountRules::isAllowedUsernameCharacter)) {
            throw ValidationException("Username may only contain ASCII letters, digits, '_' and '-'")
        }
    }

    fun validateEmail(value: String): String {
        val normalized = normalizeEmail(value)
        if (normalized.isEmpty()) throw ValidationException("Email is required")
        if (normalized.length > AccountRules.EMAIL_MAX_LENGTH) {
            throw ValidationException("Email must be at most ${AccountRules.EMAIL_MAX_LENGTH} characters")
        }
        if (!AccountRules.isValidEmail(normalized)) {
            throw ValidationException("Invalid email address")
        }
        return normalized
    }

    fun validateNickname(value: String): String {
        val trimmed = AccountRules.normalizeNickname(value)
        if (AccountRules.isValidNickname(trimmed)) return trimmed
        if (trimmed.isEmpty()) throw ValidationException("Nickname cannot be empty")
        if (trimmed.length > AccountRules.NICKNAME_MAX_LENGTH) {
            throw ValidationException("Nickname must be at most ${AccountRules.NICKNAME_MAX_LENGTH} characters")
        }
        if (trimmed.any { it.isISOControl() }) {
            throw ValidationException("Nickname contains invalid characters")
        }
        throw ValidationException("Invalid nickname")
    }
}
