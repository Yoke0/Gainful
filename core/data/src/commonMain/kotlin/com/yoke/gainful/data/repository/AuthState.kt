package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.model.UserProfile

sealed interface AuthState {
    data object LoggedOut : AuthState

    data class Authenticated(
        val profile: UserProfile?,
        val profileSync: ProfileSyncState = ProfileSyncState.Synced,
        /**
         * Monotonic session generation used to correlate async failures and to key
         * session-scoped resources (navigation ViewModels). Not shown in UI.
         */
        val sessionEpoch: Long = 0L,
    ) : AuthState

    data class Expired(
        val lastUsername: String? = null,
        val sessionExpiredEventId: Long = 0L,
    ) : AuthState
}

/** True when the account identity is known and account-scoped sync may start. */
val AuthState.canStartSync: Boolean
    get() = this is AuthState.Authenticated && profile != null

sealed interface ProfileSyncState {
    data object Synced : ProfileSyncState

    data object Refreshing : ProfileSyncState

    data class Offline(override val failure: Failure) : ProfileSyncState

    data class Error(override val failure: Failure) : ProfileSyncState

    val failure: Failure?
        get() =
            when (this) {
                is Offline -> failure
                is Error -> failure
                Synced, Refreshing -> null
            }

    val isRetryable: Boolean
        get() = this is Offline || this is Error
}

data class LogoutResult(
    val serverRevoked: Boolean,
    val localDataCleared: Boolean,
)

data class AuthNotice(
    val id: Long,
    val messages: List<AuthNoticeMessage>,
)

enum class AuthNoticeMessage {
    SERVER_SESSION_MAY_REMAIN,
}
