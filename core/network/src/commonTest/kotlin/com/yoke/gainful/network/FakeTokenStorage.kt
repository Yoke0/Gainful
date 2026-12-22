package com.yoke.gainful.network

import com.yoke.gainful.ksafe.TokenStorage

internal class FakeTokenStorage(
    accessToken: String? = null,
    refreshToken: String? = null,
) : TokenStorage {
    override var accessToken: String? = accessToken
    override var refreshToken: String? = refreshToken

    override suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
    ) {
        this.accessToken = accessToken
        this.refreshToken = refreshToken
    }

    override suspend fun clearTokens() {
        accessToken = null
        refreshToken = null
    }
}
