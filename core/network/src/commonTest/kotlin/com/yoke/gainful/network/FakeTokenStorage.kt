package com.yoke.gainful.network

import com.yoke.gainful.ksafe.TokenStorage

internal class FakeTokenStorage(
    accessToken: String? = null,
    refreshToken: String? = null,
) : TokenStorage {
    override var accessToken: String? = accessToken
        private set
    override var refreshToken: String? = refreshToken
        private set

    var saveCalls: Int = 0
        private set
    var clearCalls: Int = 0
        private set

    override suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
    ) {
        saveCalls++
        this.accessToken = accessToken
        this.refreshToken = refreshToken
    }

    override suspend fun clearTokens() {
        clearCalls++
        accessToken = null
        refreshToken = null
    }
}
