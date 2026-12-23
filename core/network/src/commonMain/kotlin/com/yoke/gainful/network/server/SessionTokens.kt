package com.yoke.gainful.network.server

import com.yoke.gainful.ksafe.TokenStorage

data class SessionTokenPair(
    val accessToken: String,
    val refreshToken: String,
)

/**
 * Token storage that stages newly issued credentials in memory until the session is
 * committed. This keeps login/register tokens out of persistent storage while the user
 * decides whether to clear old account data during an account switch.
 *
 * The [TokenStorage] view ([accessToken], [refreshToken]) exposes only the committed
 * session. Pending tokens are intentionally kept out of the authenticated client's token
 * lookup so unrelated requests cannot use them before confirmation.
 */
interface SessionTokens : TokenStorage {
    val hasPendingTokens: Boolean

    val pendingAccessToken: String?

    /** Atomically reads the committed access/refresh pair used by the auth client. */
    suspend fun currentTokens(): SessionTokenPair?

    suspend fun savePendingTokens(
        accessToken: String,
        refreshToken: String,
    )

    suspend fun commitPendingTokens()

    suspend fun discardPendingTokens()

    /**
     * Persists rotated tokens only when [expectedRefreshToken] is still the committed
     * refresh token and no newer session is staged. Returns false when the result is stale.
     */
    suspend fun rotateTokens(
        expectedRefreshToken: String,
        accessToken: String,
        refreshToken: String,
    ): Boolean

    /**
     * Clears committed tokens only if [expectedRefreshToken] is still current. Staged
     * tokens are never touched. Returns true when the caller should treat the session as
     * expired (including the already-empty case with no staged session).
     */
    suspend fun clearCommittedTokensIfCurrent(expectedRefreshToken: String): Boolean

    /** Clears committed tokens without touching staged tokens. */
    suspend fun clearCommittedTokens()
}
