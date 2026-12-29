package com.yoke.gainful.api.rest

const val AUTH_REGISTER = "/api/auth/register"
const val AUTH_REGISTER_START = "/api/auth/register/start"
const val AUTH_REGISTER_VERIFY = "/api/auth/register/verify"
const val AUTH_REGISTER_RESEND = "/api/auth/register/resend"
const val AUTH_LOGIN = "/api/auth/login"
const val AUTH_REFRESH = "/api/auth/refresh"
const val AUTH_PASSWORD_FORGOT = "/api/auth/password/forgot"
const val AUTH_PASSWORD_RESET_VERIFY = "/api/auth/password/reset/verify"
const val AUTH_PASSWORD_RESET = "/api/auth/password/reset"
const val AUTH_PASSWORD_RESET_RESEND = "/api/auth/password/reset/resend"
const val USERS_ME = "/api/users/me"
const val USERS_ME_EMAIL_START = "/api/users/me/email/start"
const val USERS_ME_EMAIL_VERIFY_OLD = "/api/users/me/email/verify-old"
const val USERS_ME_EMAIL_VERIFY_NEW = "/api/users/me/email/verify-new"
const val USERS_ME_EMAIL_RESEND = "/api/users/me/email/resend"
const val USERS_ME_EMAIL_VERIFY_START = "/api/users/me/email/verify/start"
const val USERS_ME_EMAIL_VERIFY = "/api/users/me/email/verify"
const val USERS_ME_EMAIL_VERIFY_RESEND = "/api/users/me/email/verify/resend"
const val USERS_ME_PASSWORD = "/api/users/me/password"
const val USERS_AVATAR = "/api/users/avatar"
const val USERS_AVATAR_HISTORY = "/api/users/avatar/history"
const val USERS_SESSIONS = "/api/users/sessions"
const val TRANSACTIONS = "/api/transactions"
const val WATCHLIST = "/api/watchlist"

object ApiPaths {
    fun transaction(id: String): String = "$TRANSACTIONS/$id"

    fun session(sessionId: String): String = "$USERS_SESSIONS/$sessionId"

    fun avatarHistoryRestore(fileId: String): String = "$USERS_AVATAR_HISTORY/$fileId/restore"
}
