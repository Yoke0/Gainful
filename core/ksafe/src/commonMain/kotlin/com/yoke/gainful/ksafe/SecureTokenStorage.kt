package com.yoke.gainful.ksafe

import eu.anifantakis.lib.ksafe.KSafe

class SecureTokenStorage(
    private val ksafe: KSafe,
) : TokenStorage {
    companion object {
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
    }

    override val accessToken: String?
        get() = ksafe.getDirect(KEY_ACCESS_TOKEN, null as String?)

    override val refreshToken: String?
        get() = ksafe.getDirect(KEY_REFRESH_TOKEN, null as String?)

    override suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
    ) {
        // Persist the refresh token first. Refresh tokens rotate on use, so a crash
        // between writes must not leave a new access token paired with an already
        // rotated refresh token, which would trigger reuse detection on the next refresh.
        ksafe.put(KEY_REFRESH_TOKEN, refreshToken)
        ksafe.put(KEY_ACCESS_TOKEN, accessToken)
    }

    override suspend fun clearTokens() {
        ksafe.delete(KEY_ACCESS_TOKEN)
        ksafe.delete(KEY_REFRESH_TOKEN)
    }
}
