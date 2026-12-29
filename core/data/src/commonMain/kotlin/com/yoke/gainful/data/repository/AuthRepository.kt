package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.EmailChangeStartResponse
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.ForgotPasswordResponse
import com.yoke.gainful.api.rest.PasswordResetVerifyResponse
import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.api.rest.VerifyCurrentEmailStartResponse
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
        identifier: String,
        password: String,
    ): AuthActionResult

    suspend fun register(
        username: String,
        email: String,
        password: String,
    ): AuthActionResult

    /** Starts the two-phase registration flow and returns the OTP challenge metadata. */
    suspend fun startRegistration(
        username: String,
        email: String,
        password: String,
    ): Result<RegisterStartResponse> = Result.failure(unsupportedVerification())

    /** Verifies the registration code and stages the session without activating it. */
    suspend fun verifyRegistration(
        challengeId: String,
        code: String,
    ): Result<Unit> = Result.failure(unsupportedVerification())

    suspend fun resendRegistration(challengeId: String): Result<RegisterStartResponse> =
        Result.failure(unsupportedVerification())

    /** Activates the staged registration session, including the account-switch confirmation. */
    suspend fun commitRegistration(): AuthActionResult =
        AuthActionResult.Failed(Failure.Transport.Unknown(UnsupportedOperationException("Registration is not supported")))

    /** Revokes/discards a staged registration session. */
    suspend fun cancelPendingRegistration(): Boolean = false

    suspend fun startEmailChange(
        currentPassword: String,
        newEmail: String,
    ): Result<EmailChangeStartResponse> = Result.failure(unsupportedVerification())

    suspend fun verifyEmailChangeOld(
        challengeId: String,
        code: String,
    ): Result<EmailChangeStartResponse> = Result.failure(unsupportedVerification())

    suspend fun verifyEmailChangeNew(
        challengeId: String,
        code: String,
    ): Result<Unit> = Result.failure(unsupportedVerification())

    suspend fun resendEmailChange(challengeId: String): Result<EmailChangeStartResponse> =
        Result.failure(unsupportedVerification())

    suspend fun startVerifyCurrentEmail(): Result<VerifyCurrentEmailStartResponse> =
        Result.failure(unsupportedVerification())

    suspend fun verifyCurrentEmail(
        challengeId: String,
        code: String,
    ): Result<Unit> = Result.failure(unsupportedVerification())

    suspend fun resendVerifyCurrentEmail(challengeId: String): Result<VerifyCurrentEmailStartResponse> =
        Result.failure(unsupportedVerification())

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> = Result.failure(unsupportedVerification())

    suspend fun forgotPassword(email: String): Result<ForgotPasswordResponse> =
        Result.failure(unsupportedVerification())

    suspend fun verifyPasswordReset(
        challengeId: String,
        code: String,
    ): Result<PasswordResetVerifyResponse> = Result.failure(unsupportedVerification())

    suspend fun resetPassword(
        resetTicket: String,
        newPassword: String,
    ): Result<Unit> = Result.failure(unsupportedVerification())

    suspend fun resendPasswordReset(challengeId: String): Result<ForgotPasswordResponse> =
        Result.failure(unsupportedVerification())

    /**
     * Completes a pending account switch. [clearLocalData] must be true for data owned by a
     * different account; unowned local data (no last user) may also be kept and adopted.
     */
    suspend fun confirmAccountSwitch(clearLocalData: Boolean = true): AccountSwitchResult

    suspend fun cancelAccountSwitch(): AccountSwitchCancelResult

    suspend fun logout(clearLocalData: Boolean = false): LogoutResult

    /** Forces a profile refresh for the current session. */
    suspend fun refreshProfile()

    /**
     * Refreshes the profile only when the current session has no synced profile or the
     * cached profile is older than the repository freshness window. Concurrent calls are
     * serialized, and a successful refresh satisfies callers waiting for it. Failures are
     * not cached and remain retryable.
     */
    suspend fun refreshProfileIfStale()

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

    /** Returns the current session id from the committed access token, when available. */
    suspend fun currentSessionId(): String? = null

    /**
     * Handles a server-pushed session revocation. The event is ignored when it does not target
     * the current session, so a stale connection cannot expire a newer login.
     */
    suspend fun notifySessionRevoked(sessionId: String) = Unit

    suspend fun uploadAvatar(imageBytes: ByteArray, fileName: String): Result<Unit>

    /** Returns active sessions for the current account, including the current device. */
    suspend fun getSessions(): Result<List<UserSession>>

    /** Revokes another session. The current session must use [logout] instead. */
    suspend fun revokeSession(sessionId: String): Result<Unit>

    /** Consumes the current notice, or only [noticeId] when provided. */
    fun consumeNotice(noticeId: Long? = null)

    private fun unsupportedVerification(): Throwable =
        UnsupportedOperationException("Account verification is not supported")
}
