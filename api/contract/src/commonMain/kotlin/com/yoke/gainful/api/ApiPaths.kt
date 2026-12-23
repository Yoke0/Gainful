package com.yoke.gainful.api

const val AUTH_REGISTER = "/api/auth/register"
const val AUTH_LOGIN = "/api/auth/login"
const val AUTH_REFRESH = "/api/auth/refresh"
const val USERS_ME = "/api/users/me"
const val USERS_AVATAR = "/api/users/avatar"
const val USERS_SESSIONS = "/api/users/sessions"
const val TRANSACTIONS = "/api/transactions"

object ApiPaths {
    fun transaction(id: String): String = "$TRANSACTIONS/$id"

    fun session(sessionId: String): String = "$USERS_SESSIONS/$sessionId"
}
