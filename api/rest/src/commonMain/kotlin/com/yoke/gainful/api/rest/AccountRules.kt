package com.yoke.gainful.api.rest

/**
 * Shared account validation rules used by both the server and the client.
 */
object AccountRules {
    const val USERNAME_MIN_LENGTH = 2
    const val USERNAME_MAX_LENGTH = 20
    const val EMAIL_MAX_LENGTH = 100
    const val PASSWORD_MIN_LENGTH = 8
    const val PASSWORD_MAX_LENGTH = 128
    const val NICKNAME_MAX_LENGTH = 50

    private val EMAIL_REGEX =
        Regex(
            """^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$""",
        )

    fun normalizeUsername(value: String): String = value.trim().lowercase()

    fun normalizeEmail(value: String): String = value.trim().lowercase()

    fun normalizeNickname(value: String): String = value.trim()

    fun isValidNickname(value: String): Boolean {
        val normalized = normalizeNickname(value)
        return normalized.isNotEmpty() &&
            normalized.length <= NICKNAME_MAX_LENGTH &&
            normalized.none { it.isISOControl() }
    }

    fun isAllowedUsernameCharacter(character: Char): Boolean =
        character in 'a'..'z' ||
            character in 'A'..'Z' ||
            character in '0'..'9' ||
            character == '_' ||
            character == '-'

    fun isValidRegistrationUsername(value: String): Boolean =
        value.length in USERNAME_MIN_LENGTH..USERNAME_MAX_LENGTH &&
            value.all(::isAllowedUsernameCharacter)

    fun isValidRegistrationPassword(value: String): Boolean =
        value.length in PASSWORD_MIN_LENGTH..PASSWORD_MAX_LENGTH

    fun isValidLoginPassword(value: String): Boolean =
        value.length <= PASSWORD_MAX_LENGTH

    fun isValidEmail(value: String): Boolean {
        val normalized = normalizeEmail(value)
        return normalized.length in 1..EMAIL_MAX_LENGTH &&
            normalized.none { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F } &&
            EMAIL_REGEX.matches(normalized)
    }
}
