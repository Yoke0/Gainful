package com.yoke.gainful.feature.account

import com.yoke.gainful.data.repository.AccountSwitchCancelResult
import com.yoke.gainful.data.repository.AccountSwitchResult
import com.yoke.gainful.data.repository.AuthActionResult
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

internal class TestAuthRepository : AuthRepository {
    override val authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    override val userState = MutableStateFlow(UserState())
    override val userProfile = MutableStateFlow<UserProfile?>(null)
    override val avatarEmoji = MutableStateFlow<String?>(null)
    override val notice = MutableStateFlow<AuthNotice?>(null)
    override var accountDataGeneration: Long = 0L
    override var isSessionRestored: Boolean = true

    var loginResult: AuthActionResult = AuthActionResult.Success
    var registerResult: AuthActionResult = AuthActionResult.Success
    var confirmAccountSwitchResult: AccountSwitchResult = AccountSwitchResult.Confirmed
    var cancelAccountSwitchResult: AccountSwitchCancelResult = AccountSwitchCancelResult(serverRevoked = true)
    var uploadResult: Result<Unit> = Result.success(Unit)
    var logoutResult: LogoutResult = LogoutResult(serverRevoked = true, localDataCleared = false)

    var confirmAccountSwitchGate: CompletableDeferred<Unit>? = null
    var cancelAccountSwitchGate: CompletableDeferred<Unit>? = null
    var loginGate: CompletableDeferred<Unit>? = null
    var registerGate: CompletableDeferred<Unit>? = null

    var restoreSessionCalls = 0
        private set
    var loginCalls = 0
        private set
    var registerCalls = 0
        private set
    var confirmAccountSwitchCalls = 0
        private set
    var lastConfirmAccountSwitchClearLocalData: Boolean? = null
        private set
    var cancelAccountSwitchCalls = 0
        private set
    var logoutCalls = 0
        private set
    var lastLogoutClearLocalData: Boolean? = null
        private set
    var refreshProfileCalls = 0
        private set
    var notifySessionExpiredCalls = 0
        private set
    var consumeNoticeCalls = 0
        private set

    override suspend fun restoreSession() {
        restoreSessionCalls++
    }

    override suspend fun login(
        username: String,
        password: String,
    ): AuthActionResult {
        loginCalls++
        loginGate?.await()
        return loginResult
    }

    override suspend fun register(
        username: String,
        email: String,
        password: String,
    ): AuthActionResult {
        registerCalls++
        registerGate?.await()
        return registerResult
    }

    override suspend fun confirmAccountSwitch(clearLocalData: Boolean): AccountSwitchResult {
        confirmAccountSwitchCalls++
        lastConfirmAccountSwitchClearLocalData = clearLocalData
        confirmAccountSwitchGate?.await()
        return confirmAccountSwitchResult
    }

    override suspend fun cancelAccountSwitch(): AccountSwitchCancelResult {
        cancelAccountSwitchCalls++
        cancelAccountSwitchGate?.await()
        return cancelAccountSwitchResult
    }

    override suspend fun logout(clearLocalData: Boolean): LogoutResult {
        logoutCalls++
        lastLogoutClearLocalData = clearLocalData
        return logoutResult
    }

    override suspend fun refreshProfile() {
        refreshProfileCalls++
    }

    override suspend fun updateProfile(nickname: String): Result<Unit> = Result.success(Unit)

    override suspend fun notifySessionExpired(
        failedRefreshToken: String?,
        expectedSessionEpoch: Long?,
    ) {
        notifySessionExpiredCalls++
    }

    override suspend fun setAvatarEmoji(emoji: String) {
        avatarEmoji.value = emoji
    }

    override suspend fun uploadAvatar(
        imageBytes: ByteArray,
        fileName: String,
    ): Result<Unit> = uploadResult

    override fun consumeNotice(noticeId: Long?) {
        consumeNoticeCalls++
    }
}
