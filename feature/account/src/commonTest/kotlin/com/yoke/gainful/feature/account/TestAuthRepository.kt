package com.yoke.gainful.feature.account

import com.yoke.gainful.api.rest.EmailChangeStartResponse
import com.yoke.gainful.api.rest.EmailChangeStep
import com.yoke.gainful.api.rest.ForgotPasswordResponse
import com.yoke.gainful.api.rest.PasswordResetVerifyResponse
import com.yoke.gainful.api.rest.VerifyCurrentEmailStartResponse
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.model.AvatarHistory
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import com.yoke.gainful.model.UserState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

internal class TestAuthRepository : AuthRepository {
    override val authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    override val userState = MutableStateFlow(UserState())
    override val userProfile = MutableStateFlow<UserProfile?>(null)
    override val notice = MutableStateFlow<AuthNotice?>(null)
    override var accountDataGeneration: Long = 0L
    override var isSessionRestored: Boolean = true

    var startEmailChangeResult: Result<EmailChangeStartResponse> =
        Result.success(
            EmailChangeStartResponse(
                challengeId = "email-challenge-1",
                maskedEmail = "a••••@test.com",
                expiresAt = 1_700_000_600_000L,
                resendAfterSeconds = 0,
                nextStep = EmailChangeStep.VERIFY_OLD_EMAIL,
            ),
        )
    var verifyEmailChangeOldResult: Result<EmailChangeStartResponse> =
        Result.success(
            EmailChangeStartResponse(
                challengeId = "email-challenge-2",
                maskedEmail = "n••••@test.com",
                expiresAt = 1_700_000_600_000L,
                resendAfterSeconds = 0,
                nextStep = EmailChangeStep.VERIFY_NEW_EMAIL,
            ),
        )
    var verifyEmailChangeNewResult: Result<Unit> = Result.success(Unit)
    var resendEmailChangeResult: Result<EmailChangeStartResponse> = startEmailChangeResult
    var startVerifyCurrentEmailResult: Result<VerifyCurrentEmailStartResponse> =
        Result.success(
            VerifyCurrentEmailStartResponse(
                challengeId = "verify-challenge-1",
                maskedEmail = "a••••@test.com",
                expiresAt = 1_700_000_600_000L,
                resendAfterSeconds = 0,
            ),
        )
    var verifyCurrentEmailResult: Result<Unit> = Result.success(Unit)
    var resendVerifyCurrentEmailResult: Result<VerifyCurrentEmailStartResponse> =
        startVerifyCurrentEmailResult
    var changePasswordResult: Result<Unit> = Result.success(Unit)
    var forgotPasswordResult: Result<ForgotPasswordResponse> =
        Result.success(
            ForgotPasswordResponse(
                challengeId = "forgot-challenge-1",
                maskedEmail = "a••••@test.com",
                expiresAt = 1_700_000_600_000L,
                resendAfterSeconds = 0,
            ),
        )
    var verifyPasswordResetResult: Result<PasswordResetVerifyResponse> =
        Result.success(
            PasswordResetVerifyResponse(
                resetTicket = "ticket-1",
                expiresAt = 1_700_000_300_000L,
            ),
        )
    var resetPasswordResult: Result<Unit> = Result.success(Unit)
    var resendPasswordResetResult: Result<ForgotPasswordResponse> = forgotPasswordResult
    var updateProfileResult: Result<Unit> = Result.success(Unit)
    var uploadResult: Result<Unit> = Result.success(Unit)
    var avatarHistoryResult: Result<AvatarHistory> = Result.success(AvatarHistory(null, emptyList()))
    var restoreAvatarResult: Result<Unit> = Result.success(Unit)
    var revokeSessionResult: Result<Unit> = Result.success(Unit)
    var sessions: List<UserSession> = emptyList()
    var getSessionsFailure: Throwable? = null
    var updateProfileGate: CompletableDeferred<Unit>? = null
    var uploadGate: CompletableDeferred<Unit>? = null
    var avatarHistoryGate: CompletableDeferred<Unit>? = null
    var restoreAvatarGate: CompletableDeferred<Unit>? = null
    var getSessionsGate: CompletableDeferred<Unit>? = null
    var revokeSessionGate: CompletableDeferred<Unit>? = null

    var startEmailChangeCalls = 0
        private set
    var verifyEmailChangeOldCalls = 0
        private set
    var verifyEmailChangeNewCalls = 0
        private set
    var resendEmailChangeCalls = 0
        private set
    var startVerifyCurrentEmailCalls = 0
        private set
    var verifyCurrentEmailCalls = 0
        private set
    var resendVerifyCurrentEmailCalls = 0
        private set
    var changePasswordCalls = 0
        private set
    var forgotPasswordCalls = 0
        private set
    var verifyPasswordResetCalls = 0
        private set
    var resetPasswordCalls = 0
        private set
    var resendPasswordResetCalls = 0
        private set
    var refreshProfileCalls = 0
        private set
    var refreshProfileIfStaleCalls = 0
        private set
    var updateProfileCalls = 0
        private set
    var lastUpdatedNickname: String? = null
        private set
    var uploadCalls = 0
        private set
    var lastUploadedBytes: ByteArray? = null
        private set
    var lastUploadedFileName: String? = null
        private set
    var getAvatarHistoryCalls = 0
        private set
    var restoreAvatarCalls = 0
        private set
    var lastRestoredAvatarFileId: String? = null
        private set
    var getSessionsCalls = 0
        private set
    var revokeSessionCalls = 0
        private set
    var lastRevokedSessionId: String? = null
        private set
    var notifySessionExpiredCalls = 0
        private set
    var consumeNoticeCalls = 0
        private set

    override suspend fun startEmailChange(
        currentPassword: String,
        newEmail: String,
    ): Result<EmailChangeStartResponse> {
        startEmailChangeCalls++
        return startEmailChangeResult
    }

    override suspend fun verifyEmailChangeOld(
        challengeId: String,
        code: String,
    ): Result<EmailChangeStartResponse> {
        verifyEmailChangeOldCalls++
        return verifyEmailChangeOldResult
    }

    override suspend fun verifyEmailChangeNew(
        challengeId: String,
        code: String,
    ): Result<Unit> {
        verifyEmailChangeNewCalls++
        return verifyEmailChangeNewResult
    }

    override suspend fun resendEmailChange(challengeId: String): Result<EmailChangeStartResponse> {
        resendEmailChangeCalls++
        return resendEmailChangeResult
    }

    override suspend fun startVerifyCurrentEmail(): Result<VerifyCurrentEmailStartResponse> {
        startVerifyCurrentEmailCalls++
        return startVerifyCurrentEmailResult
    }

    override suspend fun verifyCurrentEmail(
        challengeId: String,
        code: String,
    ): Result<Unit> {
        verifyCurrentEmailCalls++
        return verifyCurrentEmailResult
    }

    override suspend fun resendVerifyCurrentEmail(
        challengeId: String,
    ): Result<VerifyCurrentEmailStartResponse> {
        resendVerifyCurrentEmailCalls++
        return resendVerifyCurrentEmailResult
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> {
        changePasswordCalls++
        return changePasswordResult
    }

    override suspend fun forgotPassword(email: String): Result<ForgotPasswordResponse> {
        forgotPasswordCalls++
        return forgotPasswordResult
    }

    override suspend fun verifyPasswordReset(
        challengeId: String,
        code: String,
    ): Result<PasswordResetVerifyResponse> {
        verifyPasswordResetCalls++
        return verifyPasswordResetResult
    }

    override suspend fun resetPassword(
        resetTicket: String,
        newPassword: String,
    ): Result<Unit> {
        resetPasswordCalls++
        return resetPasswordResult
    }

    override suspend fun resendPasswordReset(challengeId: String): Result<ForgotPasswordResponse> {
        resendPasswordResetCalls++
        return resendPasswordResetResult
    }

    override suspend fun refreshProfile() {
        refreshProfileCalls++
    }

    override suspend fun refreshProfileIfStale() {
        refreshProfileIfStaleCalls++
    }

    override suspend fun updateProfile(nickname: String): Result<Unit> {
        updateProfileCalls++
        lastUpdatedNickname = nickname
        updateProfileGate?.await()
        val result = updateProfileResult
        if (result.isSuccess) {
            val current = authState.value
            if (current is AuthState.Authenticated) {
                val profile = current.profile
                if (profile != null) {
                    authState.value = current.copy(profile = profile.copy(nickname = nickname))
                }
            }
        }
        return result
    }

    override suspend fun notifySessionExpired(
        failedRefreshToken: String?,
        expectedSessionEpoch: Long?,
    ) {
        notifySessionExpiredCalls++
    }

    override suspend fun uploadAvatar(
        imageBytes: ByteArray,
        fileName: String,
    ): Result<Unit> {
        uploadCalls++
        lastUploadedBytes = imageBytes
        lastUploadedFileName = fileName
        uploadGate?.await()
        return uploadResult
    }

    override suspend fun getAvatarHistory(): Result<AvatarHistory> {
        getAvatarHistoryCalls++
        avatarHistoryGate?.await()
        return avatarHistoryResult
    }

    override suspend fun restoreAvatar(fileId: String): Result<Unit> {
        restoreAvatarCalls++
        lastRestoredAvatarFileId = fileId
        restoreAvatarGate?.await()
        return restoreAvatarResult
    }

    override suspend fun getSessions(): Result<List<UserSession>> {
        getSessionsCalls++
        getSessionsGate?.await()
        return getSessionsFailure?.let { Result.failure(it) } ?: Result.success(sessions)
    }

    override suspend fun revokeSession(sessionId: String): Result<Unit> {
        revokeSessionCalls++
        lastRevokedSessionId = sessionId
        revokeSessionGate?.await()
        val result = revokeSessionResult
        if (result.isSuccess) {
            sessions = sessions.filterNot { it.id == sessionId }
        }
        return result
    }

    override fun consumeNotice(noticeId: Long?) {
        consumeNoticeCalls++
    }
}
