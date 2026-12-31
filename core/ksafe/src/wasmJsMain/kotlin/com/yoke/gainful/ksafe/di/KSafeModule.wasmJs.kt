package com.yoke.gainful.ksafe.di

import com.yoke.gainful.ksafe.TokenStorage
import kotlinx.browser.localStorage
import org.koin.dsl.module

actual val ksafeModule =
    module {
        single<TokenStorage> { WebMemoryTokenStorage() }
    }

/**
 * Browser sessions are cookie-backed. This adapter only exposes a non-secret marker so the shared
 * auth flow attempts a refresh; it never persists tokens in browser storage.
 */
private class WebMemoryTokenStorage : TokenStorage {
    private var hasSession: Boolean = localStorage.getItem(SESSION_MARKER) == "1"

    // A non-secret marker makes the bearer auth plugin attempt one request, receive 401, and
    // invoke the cookie-backed refresh flow. The real access token is never persisted.
    private var access: String? = if (hasSession) LOCAL_REFRESH_TRIGGER else null
    private var refresh: String? = if (hasSession) LOCAL_REFRESH_TRIGGER else null

    override val accessToken: String?
        get() = access

    override val refreshToken: String?
        get() = refresh

    override suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
    ) {
        hasSession = true
        localStorage.setItem(SESSION_MARKER, "1")
        refresh = refreshToken
        access = accessToken
    }

    override suspend fun clearTokens() {
        hasSession = false
        localStorage.removeItem(SESSION_MARKER)
        access = null
        refresh = null
    }

    private companion object {
        const val SESSION_MARKER = "gainful.web.session"
        const val LOCAL_REFRESH_TRIGGER = "web-cookie-session"
    }
}
