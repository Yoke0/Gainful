package com.yoke.gainful.data.repository

import com.yoke.gainful.model.RecentAccount
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import com.yoke.gainful.model.UserState
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    val authState: StateFlow<AuthState>
    val userState: StateFlow<UserState>
    val userProfile: StateFlow<UserProfile?>
    val notice: StateFlow<AuthNotice?>

    /** Device-local recent accounts shown on the login screen. */
    val recentAccounts: StateFlow<List<RecentAccount>>

    /**
     * Monotonic generation of local account-data ownership. It advances before a
     * user-confirmed account-data clear so background writers can drop stale writes.
     */
    val accountDataGeneration: Long

    /** True once startup session convergence has completed for this repository instance. */
    val isSessionRestored: Boolean

    /** Converges persisted tokens/profile/lastUserId into a single [AuthState]. Idempotent. */
    suspend fun restoreSession()

    suspend fun login(
        username: String,
        password: String,
    ): AuthActionResult

    suspend fun register(
        username: String,
        email: String,
        password: String,
    ): AuthActionResult

    /**
     * Completes a pending account switch. [clearLocalData] must be true for data owned by a
     * different account; unowned local data (no last user) may also be kept and adopted.
     */
    suspend fun confirmAccountSwitch(clearLocalData: Boolean = true): AccountSwitchResult

    suspend fun cancelAccountSwitch(): AccountSwitchCancelResult

    suspend fun logout(clearLocalData: Boolean = false): LogoutResult

    suspend fun refreshProfile()

    /**
     * Updates the current account's display name and publishes the refreshed profile through
     * [authState]. Failures keep the cached profile; authentication failures follow the normal
     * session-expiry flow.
     */
    suspend fun updateProfile(nickname: String): Result<Unit>

    /** Notifies the app that the session cannot be renewed (e.g. detected by background sync). */
    suspend fun notifySessionExpired(
        failedRefreshToken: String? = null,
        expectedSessionEpoch: Long? = null,
    )

    suspend fun uploadAvatar(imageBytes: ByteArray, fileName: String): Result<Unit>

    /** Returns active sessions for the current account, including the current device. */
    suspend fun getSessions(): Result<List<UserSession>>

    /** Revokes another session. The current session must use [logout] instead. */
    suspend fun revokeSession(sessionId: String): Result<Unit>

    /** Consumes the current notice, or only [noticeId] when provided. */
    fun consumeNotice(noticeId: Long? = null)
}
