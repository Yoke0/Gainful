package com.yoke.gainful.ksafe

interface TokenStorage {
    val accessToken: String?
    val refreshToken: String?

    suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
    )

    suspend fun clearTokens()
}
