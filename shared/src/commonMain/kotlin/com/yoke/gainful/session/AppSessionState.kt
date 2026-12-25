package com.yoke.gainful.session

import com.yoke.gainful.data.account.LOCAL_ACCOUNT_ID
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.ProfileSyncState
import com.yoke.gainful.data.repository.canStartSync

internal const val LOCAL_SESSION_KEY = -1L

internal sealed interface SessionContent {
    data object Loading : SessionContent

    data class ProfileRetry(val profileSync: ProfileSyncState) : SessionContent

    data object Local : SessionContent

    data class Account(val sessionKey: Long) : SessionContent
}

internal data class AppSessionState(
    val showSplash: Boolean,
    val sessionKey: Long?,
    val content: SessionContent,
    val periodicSyncEnabled: Boolean,
)

internal fun resolveAppSession(
    authState: AuthState,
    scopeAccountId: String?,
    sessionReady: Boolean,
    splashFinished: Boolean,
): AppSessionState {
    val authenticated = authState as? AuthState.Authenticated
    val accountId = authenticated?.profile?.id
    val localScope = scopeAccountId == LOCAL_ACCOUNT_ID
    val showSplash = !sessionReady || !splashFinished
    val content =
        when {
            authenticated == null -> if (localScope) SessionContent.Local else SessionContent.Loading
            accountId == null -> SessionContent.ProfileRetry(authenticated.profileSync)
            accountId != scopeAccountId -> SessionContent.Loading
            else -> SessionContent.Account(authenticated.sessionEpoch)
        }
    return AppSessionState(
        showSplash = showSplash,
        sessionKey = authenticated?.sessionEpoch ?: if (localScope) LOCAL_SESSION_KEY else null,
        content = content,
        periodicSyncEnabled = !showSplash && content is SessionContent.Account && authState.canStartSync,
    )
}
