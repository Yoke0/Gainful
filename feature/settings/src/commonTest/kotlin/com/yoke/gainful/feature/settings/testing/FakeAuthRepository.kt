package com.yoke.gainful.feature.settings.testing

import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.model.AvatarHistory
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import com.yoke.gainful.model.UserState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeAuthRepository(
    initialAuthState: AuthState = AuthState.LoggedOut,
    private val refreshProfileAction: suspend FakeAuthRepository.() -> Unit = {},
    private val updateProfileAction: suspend FakeAuthRepository.(nickname: String) -> Result<Unit> = { Result.success(Unit) },
    private val notifySessionExpiredAction: suspend FakeAuthRepository.() -> Unit = {},
) : AuthRepository {
    val authStateFlow: MutableStateFlow<AuthState> = MutableStateFlow(initialAuthState)
    override val authState: StateFlow<AuthState> = authStateFlow
    override val userState: StateFlow<UserState> = MutableStateFlow(UserState())
    override val userProfile: StateFlow<UserProfile?> = MutableStateFlow(null)
    val noticeFlow: MutableStateFlow<AuthNotice?> = MutableStateFlow(null)
    override val notice: StateFlow<AuthNotice?> = noticeFlow
    override var accountDataGeneration: Long = 0L
    override val isSessionRestored: Boolean = true

    var refreshCalls = 0
        private set
    var updateProfileCalls = 0
        private set
    var lastUpdateProfileNickname: String? = null
        private set
    var notifySessionExpiredCalls = 0
        private set
    val notifySessionExpiredRefreshTokens: MutableList<String?> = mutableListOf()
    val notifySessionExpiredEpochs: MutableList<Long?> = mutableListOf()

    override suspend fun refreshProfile() {
        refreshCalls++
        refreshProfileAction()
    }

    override suspend fun refreshProfileIfStale() {
        refreshCalls++
        refreshProfileAction()
    }

    override suspend fun updateProfile(nickname: String): Result<Unit> {
        updateProfileCalls++
        lastUpdateProfileNickname = nickname
        return updateProfileAction(nickname)
    }

    override suspend fun notifySessionExpired(
        failedRefreshToken: String?,
        expectedSessionEpoch: Long?,
    ) {
        notifySessionExpiredCalls++
        notifySessionExpiredRefreshTokens += failedRefreshToken
        notifySessionExpiredEpochs += expectedSessionEpoch
        notifySessionExpiredAction()
    }

    override suspend fun uploadAvatar(
        imageBytes: ByteArray,
        fileName: String,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun getAvatarHistory(): Result<AvatarHistory> =
        Result.success(AvatarHistory(null, emptyList()))

    override suspend fun restoreAvatar(fileId: String): Result<Unit> = Result.success(Unit)

    override suspend fun getSessions(): Result<List<UserSession>> = Result.success(emptyList())

    override suspend fun revokeSession(sessionId: String): Result<Unit> = Result.success(Unit)

    override fun consumeNotice(noticeId: Long?) {
        if (noticeId == null || noticeFlow.value?.id == noticeId) {
            noticeFlow.value = null
        }
    }
}
