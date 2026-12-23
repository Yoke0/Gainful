package com.yoke.gainful.network.server

import com.yoke.gainful.ksafe.TokenStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [SessionTokens] backed by a persistent [TokenStorage]. Freshly issued tokens are staged in
 * memory and only written to persistent storage when the session is committed, so login and
 * registration can be cancelled or rejected without disturbing the stored session.
 */
internal class DefaultSessionTokens(
    private val persistentStorage: TokenStorage,
) : SessionTokens {
    private val pending = MutableStateFlow<PendingTokens?>(null)
    private val mutex = Mutex()

    override val hasPendingTokens: Boolean
        get() = pending.value != null

    override val pendingAccessToken: String?
        get() = pending.value?.accessToken

    override val accessToken: String?
        get() = persistentStorage.accessToken

    override val refreshToken: String?
        get() = persistentStorage.refreshToken

    override suspend fun currentTokens(): SessionTokenPair? =
        mutex.withLock {
            val access = persistentStorage.accessToken ?: return@withLock null
            SessionTokenPair(accessToken = access, refreshToken = persistentStorage.refreshToken.orEmpty())
        }

    override suspend fun savePendingTokens(
        accessToken: String,
        refreshToken: String,
    ) {
        mutex.withLock {
            pending.value = PendingTokens(accessToken, refreshToken)
        }
    }

    override suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
    ) {
        mutex.withLock {
            if (pending.value == null) {
                persistentStorage.saveTokens(accessToken, refreshToken)
            }
        }
    }

    override suspend fun rotateTokens(
        expectedRefreshToken: String,
        accessToken: String,
        refreshToken: String,
    ): Boolean =
        mutex.withLock {
            if (pending.value != null) return@withLock false
            if (persistentStorage.refreshToken != expectedRefreshToken) return@withLock false
            persistentStorage.saveTokens(accessToken, refreshToken)
            true
        }

    override suspend fun clearCommittedTokensIfCurrent(expectedRefreshToken: String): Boolean =
        mutex.withLock {
            val current = persistentStorage.refreshToken
            when {
                current == expectedRefreshToken -> {
                    persistentStorage.clearTokens()
                    true
                }

                current != null -> {
                    false
                }

                // No committed session remains. Do not clear a newer staged login.
                pending.value != null -> {
                    false
                }

                else -> {
                    persistentStorage.clearTokens()
                    true
                }
            }
        }

    override suspend fun clearCommittedTokens() {
        mutex.withLock {
            persistentStorage.clearTokens()
        }
    }

    override suspend fun commitPendingTokens() {
        mutex.withLock {
            val staged = pending.value ?: return@withLock
            persistentStorage.saveTokens(staged.accessToken, staged.refreshToken)
            pending.value = null
        }
    }

    override suspend fun discardPendingTokens() {
        mutex.withLock {
            pending.value = null
        }
    }

    override suspend fun clearTokens() {
        mutex.withLock {
            try {
                persistentStorage.clearTokens()
            } finally {
                pending.value = null
            }
        }
    }

    private data class PendingTokens(
        val accessToken: String,
        val refreshToken: String,
    )
}
