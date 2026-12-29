package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.AuthResponse
import com.yoke.gainful.api.rest.ChangePasswordRequest
import com.yoke.gainful.api.rest.EmailChangeStartRequest
import com.yoke.gainful.api.rest.EmailChangeStartResponse
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.ForgotPasswordRequest
import com.yoke.gainful.api.rest.ForgotPasswordResponse
import com.yoke.gainful.api.rest.LoginRequest
import com.yoke.gainful.api.rest.PasswordResetRequest
import com.yoke.gainful.api.rest.PasswordResetVerifyResponse
import com.yoke.gainful.api.rest.RegisterRequest
import com.yoke.gainful.api.rest.RegisterStartRequest
import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.api.rest.ResendCodeRequest
import com.yoke.gainful.api.rest.SessionResponse
import com.yoke.gainful.api.rest.UpdateProfileRequest
import com.yoke.gainful.api.rest.UserResponse
import com.yoke.gainful.api.rest.VerifyCodeRequest
import com.yoke.gainful.api.rest.VerifyCurrentEmailStartResponse
import com.yoke.gainful.data.account.AccountDataChecker
import com.yoke.gainful.data.account.AccountDataCleaner
import com.yoke.gainful.data.device.DeviceInfoProvider
import com.yoke.gainful.datastore.AccountStateDataSource
import com.yoke.gainful.datastore.RecentAccountsDataSource
import com.yoke.gainful.datastore.UserDataSource
import com.yoke.gainful.model.RecentAccount
import com.yoke.gainful.model.UserDevice
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import com.yoke.gainful.model.UserState
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import com.yoke.gainful.network.server.AuthenticatedApi
import com.yoke.gainful.network.server.PublicApi
import com.yoke.gainful.network.server.SessionExpiryNotifier
import com.yoke.gainful.network.server.SessionTokens
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.time.Clock

internal const val PROFILE_FRESHNESS_TTL_MILLIS = 5 * 60_000L

internal class AuthRepositoryImpl(
    private val publicApi: PublicApi,
    private val authenticatedApi: AuthenticatedApi,
    private val sessionTokens: SessionTokens,
    private val sessionExpiryNotifier: SessionExpiryNotifier,
    private val userDataSource: UserDataSource,
    private val accountStateDataSource: AccountStateDataSource,
    private val recentAccountsDataSource: RecentAccountsDataSource,
    private val accountDataChecker: AccountDataChecker,
    private val accountDataCleaner: AccountDataCleaner,
    private val syncLifecycleRegistry: SyncLifecycleRegistry,
    private val deviceInfoProvider: DeviceInfoProvider,
    private val localAccountRepository: LocalAccountRepository? = null,
    private val backgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : AuthRepository, AccountSessionAuth {
    private val authOperationMutex = Mutex()
    private val stateMutex = Mutex()
    private val restoreMutex = Mutex()
    private val profileRefreshMutex = Mutex()

    private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _userState = MutableStateFlow(UserState())
    override val userState: StateFlow<UserState> = _userState.asStateFlow()

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    override val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val _notice = MutableStateFlow<AuthNotice?>(null)
    override val notice: StateFlow<AuthNotice?> = _notice.asStateFlow()

    private val _recentAccounts = MutableStateFlow<List<RecentAccount>>(emptyList())
    override val recentAccounts: StateFlow<List<RecentAccount>> = _recentAccounts.asStateFlow()

    private val sessionEpochState = MutableStateFlow(0L)
    private val pendingSwitch = MutableStateFlow<PendingAccountSwitch?>(null)
    private val pendingVerification = MutableStateFlow<PendingVerification?>(null)
    private val restoredState = MutableStateFlow(false)
    private val accountDataGenerationState = MutableStateFlow(0L)
    private val logoutInProgressState = MutableStateFlow(false)
    private val noticeIdState = MutableStateFlow(0L)
    private var profileFetchedAtMillis: Long? = null
    private var profileFetchedAtSessionEpoch: Long? = null

    override val accountDataGeneration: Long
        get() = accountDataGenerationState.value

    override val currentAccountId: String?
        get() = (_authState.value as? AuthState.Authenticated)?.profile?.id

    override val isSessionRestored: Boolean
        get() = restoredState.value

    private var expiredEventId = 0L

    private val sessionEpoch: Long
        get() = sessionEpochState.value

    private val pendingAccountSwitch: PendingAccountSwitch?
        get() = pendingSwitch.value

    private val logoutInProgress: Boolean
        get() = logoutInProgressState.value

    init {
        sessionExpiryNotifier.register { failedRefreshToken ->
            handleSessionExpired(failedRefreshToken = failedRefreshToken)
        }
    }

    override suspend fun restoreSession() {
        authOperationMutex.withLock {
            if (isSessionRestored) return
            restoreMutex.withLock {
                if (isSessionRestored) return@withLock
                loadRecentAccountsBestEffort()
                try {
                    val lastUserId = ensureLastUserIdInitialized()
                    val hasTokens = hasStoredTokens()
                    val cachedProfile = userDataSource.getProfile()
                    val hasAccountData = accountDataChecker.snapshot().hasAccountData
                    var refreshEpoch: Long? = null
                    var restoredProfile: UserProfile? = null
                    stateMutex.withLock {
                        when {
                            hasTokens && cachedProfile != null -> {
                                if (lastUserId != null && lastUserId != cachedProfile.id && hasAccountData) {
                                    clearStoredAuth(clearProfile = true)
                                    clearCachedTokensBestEffort()
                                    pendingSwitch.value = null
                                    setAuthState(AuthState.LoggedOut)
                                } else {
                                    if (lastUserId == null || lastUserId != cachedProfile.id) {
                                        accountStateDataSource.setLastUserId(cachedProfile.id)
                                    }
                                    beginAuthenticatedLocked(cachedProfile, ProfileSyncState.Refreshing)
                                    refreshEpoch = sessionEpoch
                                    restoredProfile = cachedProfile
                                }
                            }

                            hasTokens -> {
                                if (lastUserId == null && hasAccountData) {
                                    clearStoredAuth(clearProfile = true)
                                    clearCachedTokensBestEffort()
                                    pendingSwitch.value = null
                                    setAuthState(AuthState.LoggedOut)
                                } else {
                                    beginAuthenticatedLocked(profile = null, sync = ProfileSyncState.Refreshing)
                                    refreshEpoch = sessionEpoch
                                }
                            }

                            cachedProfile != null -> {
                                if (lastUserId == null) {
                                    accountStateDataSource.setLastUserId(cachedProfile.id)
                                }
                                clearStoredAuth(clearProfile = true)
                                clearCachedTokensBestEffort()
                                pendingSwitch.value = null
                                setAuthState(AuthState.LoggedOut)
                            }

                            else -> {
                                pendingSwitch.value = null
                                setAuthState(AuthState.LoggedOut)
                            }
                        }
                    }
                    restoredProfile?.let { recordRecentAccount(it.username, it.avatarUrl) }
                    refreshEpoch?.let { epoch ->
                        backgroundScope.launch {
                            refreshProfileInternal(expectedEpoch = epoch, force = false)
                        }
                    }
                    restoredState.value = true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A transient storage/DB read failure must not destroy valid persisted auth.
                    // Stay signed out for this process; the next launch retries convergence.
                    stateMutex.withLock {
                        pendingSwitch.value = null
                        setAuthState(AuthState.LoggedOut)
                    }
                    restoredState.value = true
                }
            }
        }
    }

    override suspend fun login(
        identifier: String,
        password: String,
    ): AuthActionResult =
        authenticate {
            publicApi.login(LoginRequest(username = identifier, password = password, device = deviceInfoProvider.current()))
        }

    override suspend fun register(
        username: String,
        email: String,
        password: String,
    ): AuthActionResult =
        authenticate {
            publicApi.register(
                RegisterRequest(
                    username = username,
                    email = email,
                    password = password,
                    device = deviceInfoProvider.current(),
                ),
            )
        }

    override suspend fun startRegistration(
        username: String,
        email: String,
        password: String,
    ): Result<RegisterStartResponse> =
        authOperationMutex.withLock {
            if (pendingAccountSwitch != null) {
                return@withLock Result.failure(
                    Failure.Transport.Unknown(IllegalStateException("An account switch is already pending")),
                )
            }
            if (pendingVerification.value != null) {
                cancelPendingVerification(revoke = true)
            }
            try {
                Result.success(
                    publicApi.startRegistration(
                        RegisterStartRequest(
                            username = username,
                            email = email,
                            password = password,
                            device = deviceInfoProvider.current(),
                        ),
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Failure) {
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(Failure.Transport.Unknown(e))
            }
        }

    override suspend fun verifyRegistration(
        challengeId: String,
        code: String,
    ): Result<Unit> =
        authOperationMutex.withLock {
            when (
                val result =
                    beginVerification {
                        publicApi.verifyRegistration(
                            VerifyCodeRequest(challengeId = challengeId, code = code),
                        )
                    }
            ) {
                is AccountVerificationResult.Success -> Result.success(Unit)
                is AccountVerificationResult.Failed -> Result.failure(result.failure)
            }
        }

    override suspend fun resendRegistration(challengeId: String): Result<RegisterStartResponse> =
        try {
            Result.success(
                publicApi.resendRegistration(ResendCodeRequest(challengeId = challengeId)),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Failure) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Failure.Transport.Unknown(e))
        }

    override suspend fun commitRegistration(): AuthActionResult =
        when (val result = commitVerifiedAccount()) {
            is AccountSessionResult.Success -> AuthActionResult.Success
            AccountSessionResult.SessionExpired -> AuthActionResult.SessionExpired
            is AccountSessionResult.Failed -> AuthActionResult.Failed(result.failure)
        }

    override suspend fun cancelPendingRegistration(): Boolean = cancelVerifiedAccount()

    override suspend fun verifyAccount(
        identifier: String,
        password: String,
    ): AccountVerificationResult =
        authOperationMutex.withLock {
            beginVerification {
                publicApi.login(LoginRequest(username = identifier, password = password, device = deviceInfoProvider.current()))
            }
        }

    override suspend fun verifyRegistration(
        username: String,
        email: String,
        password: String,
    ): AccountVerificationResult =
        authOperationMutex.withLock {
            beginVerification {
                publicApi.register(
                    RegisterRequest(
                        username = username,
                        email = email,
                        password = password,
                        device = deviceInfoProvider.current(),
                    ),
                )
            }
        }

    override suspend fun commitVerifiedAccount(): AccountSessionResult =
        authOperationMutex.withLock {
            val pending =
                pendingVerification.value
                    ?: return@withLock AccountSessionResult.Failed(
                        Failure.Transport.Unknown(IllegalStateException("No verified account")),
                    )
            if (!sessionTokens.hasPendingTokens) {
                pendingVerification.value = null
                return@withLock AccountSessionResult.SessionExpired
            }
            syncLifecycleRegistry.stopAndAwait()
            if (_authState.value is AuthState.Authenticated && hasStoredTokens()) {
                try {
                    authenticatedApi.logout()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The old session may still exist on the server; the local switch must proceed.
                }
            }
            clearCachedTokensBestEffort()
            try {
                sessionTokens.clearCommittedTokens()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The pending tokens are still staged; activateSession reports the real failure.
            }
            val result = activateSession(pending.userId, pending.username, awaitProfile = false)
            pendingVerification.value = null
            when (result) {
                AuthActionResult.Success -> {
                    AccountSessionResult.Success(pending.userId)
                }

                AuthActionResult.SessionExpired -> {
                    AccountSessionResult.SessionExpired
                }

                is AuthActionResult.Failed -> {
                    AccountSessionResult.Failed(result.failure)
                }

                is AuthActionResult.AccountSwitchRequired -> {
                    AccountSessionResult.Failed(
                        Failure.Transport.Unknown(IllegalStateException("Unexpected account switch")),
                    )
                }
            }
        }

    override suspend fun cancelVerifiedAccount(): Boolean =
        authOperationMutex.withLock {
            cancelPendingVerification(revoke = true)
        }

    override suspend fun stopSync() {
        syncLifecycleRegistry.stopAndAwait()
    }

    override suspend fun logoutSession(): LogoutResult =
        authOperationMutex.withLock {
            cancelPendingVerification(revoke = true)
            logoutInternal(clearLocalData = false)
        }

    override suspend fun restoreAccountSession(
        accountId: String,
        profileSnapshot: UserProfile,
    ): Boolean =
        authOperationMutex.withLock {
            restoreMutex.withLock {
                if (isSessionRestored) {
                    return@withLock currentAccountId == accountId && _authState.value is AuthState.Authenticated
                }
                loadRecentAccountsBestEffort()
                try {
                    if (!hasStoredTokens()) {
                        stateMutex.withLock {
                            clearStoredAuth(clearProfile = true)
                            pendingSwitch.value = null
                            pendingVerification.value = null
                            setAuthState(AuthState.LoggedOut)
                        }
                        restoredState.value = true
                        return@withLock false
                    }
                    accountStateDataSource.setLastUserId(accountId)
                    userDataSource.replaceProfile(profileSnapshot)
                    stateMutex.withLock {
                        pendingVerification.value = null
                        beginAuthenticatedLocked(profileSnapshot, ProfileSyncState.Refreshing)
                    }
                    val epoch = sessionEpoch
                    backgroundScope.launch {
                        refreshProfileInternal(expectedEpoch = epoch, force = false)
                    }
                    restoredState.value = true
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    stateMutex.withLock {
                        pendingSwitch.value = null
                        pendingVerification.value = null
                        clearStoredAuth(clearProfile = true)
                        setAuthState(AuthState.LoggedOut)
                    }
                    restoredState.value = true
                    false
                }
            }
        }

    override suspend fun startEmailChange(
        currentPassword: String,
        newEmail: String,
    ): Result<EmailChangeStartResponse> =
        runAuthenticated {
            authenticatedApi.startEmailChange(
                EmailChangeStartRequest(
                    currentPassword = currentPassword,
                    newEmail = newEmail,
                ),
            )
        }

    override suspend fun verifyEmailChangeOld(
        challengeId: String,
        code: String,
    ): Result<EmailChangeStartResponse> =
        runAuthenticated {
            authenticatedApi.verifyEmailChangeOld(
                VerifyCodeRequest(challengeId = challengeId, code = code),
            )
        }

    override suspend fun verifyEmailChangeNew(
        challengeId: String,
        code: String,
    ): Result<Unit> {
        val epoch = sessionEpoch
        val accountId = _userProfile.value?.id
        return try {
            val result =
                runAuthenticated(expectedEpoch = epoch) {
                    profileRefreshMutex.withLock {
                        val response =
                            authenticatedApi.verifyEmailChangeNew(
                                VerifyCodeRequest(challengeId = challengeId, code = code),
                            )
                        applyProfileResponse(response, expectedEpoch = epoch, expectedAccountId = accountId)
                    }
                }
            val failure = result.exceptionOrNull()
            if (failure != null && failure.isUncertainProfileMutationFailure()) {
                invalidateProfileFreshness(epoch)
            }
            result
        } catch (e: CancellationException) {
            withContext(NonCancellable) { invalidateProfileFreshness(epoch) }
            throw e
        }
    }

    override suspend fun resendEmailChange(challengeId: String): Result<EmailChangeStartResponse> =
        runAuthenticated {
            authenticatedApi.resendEmailChange(ResendCodeRequest(challengeId = challengeId))
        }

    override suspend fun startVerifyCurrentEmail(): Result<VerifyCurrentEmailStartResponse> =
        runAuthenticated { authenticatedApi.startVerifyCurrentEmail() }

    override suspend fun verifyCurrentEmail(
        challengeId: String,
        code: String,
    ): Result<Unit> {
        val epoch = sessionEpoch
        val accountId = _userProfile.value?.id
        return try {
            val result =
                runAuthenticated(expectedEpoch = epoch) {
                    profileRefreshMutex.withLock {
                        val response =
                            authenticatedApi.verifyCurrentEmail(
                                VerifyCodeRequest(challengeId = challengeId, code = code),
                            )
                        applyProfileResponse(response, expectedEpoch = epoch, expectedAccountId = accountId)
                    }
                }
            val failure = result.exceptionOrNull()
            if (failure != null && failure.isUncertainProfileMutationFailure()) {
                invalidateProfileFreshness(epoch)
            }
            result
        } catch (e: CancellationException) {
            withContext(NonCancellable) { invalidateProfileFreshness(epoch) }
            throw e
        }
    }

    override suspend fun resendVerifyCurrentEmail(
        challengeId: String,
    ): Result<VerifyCurrentEmailStartResponse> =
        runAuthenticated {
            authenticatedApi.resendVerifyCurrentEmail(
                ResendCodeRequest(challengeId = challengeId),
            )
        }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> {
        val epoch = sessionEpoch
        return try {
            runAuthenticated(expectedEpoch = epoch) {
                profileRefreshMutex.withLock {
                    try {
                        authenticatedApi.changePassword(
                            ChangePasswordRequest(
                                currentPassword = currentPassword,
                                newPassword = newPassword,
                            ),
                        )
                        clearProfileFreshnessLocked(epoch)
                    } catch (e: CancellationException) {
                        clearProfileFreshnessLocked(epoch)
                        throw e
                    } catch (e: Exception) {
                        if (e.isUncertainProfileMutationFailure()) {
                            clearProfileFreshnessLocked(epoch)
                        }
                        throw e
                    }
                }
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { invalidateProfileFreshness(epoch) }
            throw e
        }
    }

    override suspend fun forgotPassword(email: String): Result<ForgotPasswordResponse> =
        try {
            Result.success(publicApi.forgotPassword(ForgotPasswordRequest(email = email)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Failure) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Failure.Transport.Unknown(e))
        }

    override suspend fun verifyPasswordReset(
        challengeId: String,
        code: String,
    ): Result<PasswordResetVerifyResponse> =
        try {
            Result.success(
                publicApi.verifyPasswordReset(
                    VerifyCodeRequest(challengeId = challengeId, code = code),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Failure) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Failure.Transport.Unknown(e))
        }

    override suspend fun resetPassword(
        resetTicket: String,
        newPassword: String,
    ): Result<Unit> =
        try {
            publicApi.resetPassword(
                PasswordResetRequest(
                    resetTicket = resetTicket,
                    newPassword = newPassword,
                ),
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Failure) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Failure.Transport.Unknown(e))
        }

    override suspend fun resendPasswordReset(challengeId: String): Result<ForgotPasswordResponse> =
        try {
            Result.success(
                publicApi.resendPasswordReset(ResendCodeRequest(challengeId = challengeId)),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Failure) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Failure.Transport.Unknown(e))
        }

    private suspend fun <T> runAuthenticated(
        expectedEpoch: Long = sessionEpoch,
        block: suspend () -> T,
    ): Result<T> {
        if (logoutInProgress || expectedEpoch != sessionEpoch || _authState.value !is AuthState.Authenticated) {
            return Result.failure(Failure.Transport.Unknown(IllegalStateException("Session changed")))
        }
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: RefreshTokenExpiredException) {
            handleSessionExpired(
                failedRefreshToken = e.refreshToken,
                expectedSessionEpoch = expectedEpoch,
            )
            Result.failure(Failure.Http(HttpStatusCode.Unauthorized, "Session expired"))
        } catch (e: StaleSessionRefreshException) {
            Result.failure(Failure.Transport.Unknown(e))
        } catch (e: Failure) {
            if (e.status == HttpStatusCode.Unauthorized || e.status == HttpStatusCode.Forbidden) {
                handleSessionExpired(expectedSessionEpoch = expectedEpoch)
            }
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Failure.Transport.Unknown(e))
        }
    }

    private suspend fun applyProfileResponse(
        response: UserResponse,
        expectedEpoch: Long,
        expectedAccountId: String?,
    ) {
        val profile = response.toProfile()
        val accepted =
            stateMutex.withLock {
                if (
                    logoutInProgress ||
                    expectedEpoch != sessionEpoch ||
                    _authState.value !is AuthState.Authenticated
                ) {
                    return@withLock false
                }
                if (expectedAccountId != null && profile.id != expectedAccountId) {
                    return@withLock false
                }
                try {
                    userDataSource.saveProfile(profile)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The in-memory profile is still current; a later refresh repairs storage.
                }
                updateAuthenticatedLocked(profile, ProfileSyncState.Synced)
                true
            }
        if (accepted) {
            markProfileFreshLocked(expectedEpoch)
            syncRegistryProfile(profile)
        }
    }

    private suspend fun beginVerification(request: suspend () -> AuthResponse): AccountVerificationResult {
        if (pendingAccountSwitch != null) {
            return AccountVerificationResult.Failed(
                Failure.Transport.Unknown(IllegalStateException("An account switch is already pending")),
            )
        }
        if (pendingVerification.value != null) {
            cancelPendingVerification(revoke = true)
        }
        val response =
            try {
                request()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Failure) {
                return AccountVerificationResult.Failed(e)
            } catch (e: Exception) {
                return AccountVerificationResult.Failed(Failure.Transport.Unknown(e))
            }
        try {
            sessionTokens.savePendingTokens(response.accessToken, response.refreshToken)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            clearCachedTokensBestEffort()
            try {
                authenticatedApi.revokeStagedSession(response.accessToken)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort cleanup of the uncommitted server session.
            }
            return AccountVerificationResult.Failed(Failure.Transport.Unknown(e))
        }
        pendingVerification.value = PendingVerification(response.userId, response.username)
        return AccountVerificationResult.Success(response.userId, response.username)
    }

    private suspend fun cancelPendingVerification(revoke: Boolean): Boolean {
        if (pendingVerification.value == null) return true
        val pendingAccessToken = sessionTokens.pendingAccessToken
        var serverRevoked = true
        if (revoke) {
            clearCachedTokensBestEffort()
            if (pendingAccessToken != null) {
                try {
                    authenticatedApi.revokeStagedSession(pendingAccessToken)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    serverRevoked = false
                }
            } else {
                serverRevoked = false
            }
        }
        sessionTokens.discardPendingTokens()
        pendingVerification.value = null
        clearCachedTokensBestEffort()
        return serverRevoked
    }

    override suspend fun confirmAccountSwitch(clearLocalData: Boolean): AccountSwitchResult =
        authOperationMutex.withLock {
            withContext(NonCancellable) {
                confirmAccountSwitchInternal(clearLocalData)
            }
        }

    override suspend fun cancelAccountSwitch(): AccountSwitchCancelResult =
        authOperationMutex.withLock {
            withContext(NonCancellable) {
                cancelAccountSwitchInternal(revoke = true)
            }
        }

    override suspend fun logout(clearLocalData: Boolean): LogoutResult =
        authOperationMutex.withLock {
            withContext(NonCancellable) {
                logoutInternal(clearLocalData)
            }
        }

    override suspend fun refreshProfile() {
        val epoch = sessionEpoch
        backgroundScope.async { refreshProfileInternal(expectedEpoch = epoch, force = true) }.await()
    }

    override suspend fun refreshProfileIfStale() {
        val epoch = sessionEpoch
        backgroundScope.async { refreshProfileInternal(expectedEpoch = epoch, force = false) }.await()
    }

    override suspend fun updateProfile(nickname: String): Result<Unit> {
        val epoch = sessionEpoch
        if (logoutInProgress || _authState.value !is AuthState.Authenticated) {
            return Result.failure(Failure.Transport.Unknown(IllegalStateException("Not authenticated")))
        }
        return try {
            // Serialize with profile refreshes so a stale refresh cannot overwrite the new name.
            val response =
                profileRefreshMutex.withLock profileLock@{
                    if (logoutInProgress || epoch != sessionEpoch || _authState.value !is AuthState.Authenticated) {
                        return@profileLock null
                    }
                    val updatedResponse =
                        authenticatedApi.updateProfile(UpdateProfileRequest(nickname = nickname))
                    val persisted =
                        stateMutex.withLock stateLock@{
                            if (
                                logoutInProgress ||
                                epoch != sessionEpoch ||
                                _authState.value !is AuthState.Authenticated
                            ) {
                                return@stateLock false
                            }
                            val profile = updatedResponse.toProfile()
                            try {
                                userDataSource.saveProfile(profile)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                // The in-memory profile is still current; a later refresh repairs storage.
                            }
                            updateAuthenticatedLocked(profile, ProfileSyncState.Synced)
                            true
                        }
                    if (persisted) {
                        markProfileFreshLocked(epoch)
                        updatedResponse
                    } else {
                        null
                    }
                }
            if (response == null) {
                return Result.failure(
                    Failure.Transport.Unknown(IllegalStateException("Session changed")),
                )
            }
            syncRegistryProfile(response.toProfile())
            Result.success(Unit)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { invalidateProfileFreshness(epoch) }
            throw e
        } catch (e: RefreshTokenExpiredException) {
            handleSessionExpired(failedRefreshToken = e.refreshToken, expectedSessionEpoch = epoch)
            Result.failure(Failure.Http(HttpStatusCode.Unauthorized, "Session expired"))
        } catch (e: StaleSessionRefreshException) {
            invalidateProfileFreshness(epoch)
            Result.failure(Failure.Transport.Unknown(e))
        } catch (e: Failure) {
            if (e.status == HttpStatusCode.Unauthorized || e.status == HttpStatusCode.Forbidden) {
                handleSessionExpired(expectedSessionEpoch = epoch)
            } else if (e.isUncertainProfileMutationFailure()) {
                invalidateProfileFreshness(epoch)
            }
            Result.failure(e)
        } catch (e: Exception) {
            invalidateProfileFreshness(epoch)
            Result.failure(Failure.Transport.Unknown(e))
        }
    }

    override suspend fun notifySessionExpired(
        failedRefreshToken: String?,
        expectedSessionEpoch: Long?,
    ) {
        handleSessionExpired(
            failedRefreshToken = failedRefreshToken,
            expectedSessionEpoch = expectedSessionEpoch,
        )
    }

    override suspend fun currentSessionId(): String? = currentSessionIdFromAccessToken()

    override suspend fun notifySessionRevoked(sessionId: String) {
        val epoch = sessionEpoch
        if (currentSessionIdFromAccessToken() == sessionId) {
            handleSessionExpired(expectedSessionEpoch = epoch)
        }
    }

    override suspend fun uploadAvatar(
        imageBytes: ByteArray,
        fileName: String,
    ): Result<Unit> {
        val epoch = sessionEpoch
        return try {
            // Serialize with other full-profile writers so a stale response cannot overwrite
            // a newer nickname or avatar.
            profileRefreshMutex.withLock {
                val avatarUrl = authenticatedApi.uploadAvatar(imageBytes, fileName)
                stateMutex.withLock {
                    if (logoutInProgress || epoch != sessionEpoch) return@withLock
                    val current = _authState.value
                    if (current is AuthState.Authenticated && current.profile != null) {
                        val updated = current.profile.copy(avatarUrl = avatarUrl)
                        try {
                            userDataSource.saveProfile(updated)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Keep the in-memory avatar even if persistence fails.
                        }
                        updateAuthenticatedLocked(updated, current.profileSync)
                    }
                }
            }
            _userProfile.value?.let { recordRecentAccount(it.username, it.avatarUrl) }
            syncRegistryProfile(_userProfile.value)
            Result.success(Unit)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { invalidateProfileFreshness(epoch) }
            throw e
        } catch (e: RefreshTokenExpiredException) {
            handleSessionExpired(failedRefreshToken = e.refreshToken, expectedSessionEpoch = epoch)
            Result.failure(Failure.Http(HttpStatusCode.Unauthorized, "Session expired"))
        } catch (e: StaleSessionRefreshException) {
            invalidateProfileFreshness(epoch)
            Result.failure(Failure.Transport.Unknown(e))
        } catch (e: Failure) {
            if (e.status == HttpStatusCode.Unauthorized || e.status == HttpStatusCode.Forbidden) {
                handleSessionExpired(expectedSessionEpoch = epoch)
            } else if (e.isUncertainProfileMutationFailure()) {
                invalidateProfileFreshness(epoch)
            }
            Result.failure(e)
        } catch (e: Exception) {
            invalidateProfileFreshness(epoch)
            Result.failure(Failure.Transport.Unknown(e))
        }
    }

    override suspend fun getSessions(): Result<List<UserSession>> {
        val epoch = sessionEpoch
        if (logoutInProgress || _authState.value !is AuthState.Authenticated) {
            return Result.failure(Failure.Transport.Unknown(IllegalStateException("Not authenticated")))
        }
        return try {
            val currentSessionId = currentSessionIdFromAccessToken()
            val mappedSessions =
                authenticatedApi.getSessions().map { response ->
                    UserSession(
                        id = response.id,
                        deviceInfo = response.deviceInfo,
                        device =
                            response.device?.let { device ->
                                UserDevice(
                                    platform = device.platform,
                                    model = device.model,
                                    osVersion = device.osVersion,
                                    appVersion = device.appVersion,
                                )
                            },
                        ipAddress = response.ipAddress,
                        createdAt = response.createdAt,
                        lastActiveAt = response.lastActiveAt,
                        isCurrent = response.isCurrent,
                    )
                }
            val sessions =
                if (mappedSessions.any { it.isCurrent }) {
                    mappedSessions
                } else {
                    mappedSessions.map { session ->
                        if (session.id == currentSessionId) {
                            session.copy(isCurrent = true)
                        } else {
                            session
                        }
                    }
                }
            if (logoutInProgress || epoch != sessionEpoch || _authState.value !is AuthState.Authenticated) {
                Result.failure(Failure.Transport.Unknown(IllegalStateException("Session changed")))
            } else {
                Result.success(sessions)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RefreshTokenExpiredException) {
            handleSessionExpired(failedRefreshToken = e.refreshToken, expectedSessionEpoch = epoch)
            Result.failure(Failure.Http(HttpStatusCode.Unauthorized, "Session expired"))
        } catch (e: StaleSessionRefreshException) {
            Result.failure(Failure.Transport.Unknown(e))
        } catch (e: Failure) {
            if (e.status == HttpStatusCode.Unauthorized || e.status == HttpStatusCode.Forbidden) {
                handleSessionExpired(expectedSessionEpoch = epoch)
            }
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Failure.Transport.Unknown(e))
        }
    }

    override suspend fun revokeSession(sessionId: String): Result<Unit> {
        val epoch = sessionEpoch
        if (logoutInProgress || _authState.value !is AuthState.Authenticated) {
            return Result.failure(Failure.Transport.Unknown(IllegalStateException("Not authenticated")))
        }
        if (sessionId == currentSessionIdFromAccessToken()) {
            return Result.failure(
                Failure.Http(HttpStatusCode.BadRequest, "Cannot revoke the current session"),
            )
        }
        return try {
            authenticatedApi.revokeSession(sessionId)
            if (logoutInProgress || epoch != sessionEpoch) {
                Result.failure(Failure.Transport.Unknown(IllegalStateException("Session changed")))
            } else {
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RefreshTokenExpiredException) {
            handleSessionExpired(failedRefreshToken = e.refreshToken, expectedSessionEpoch = epoch)
            Result.failure(Failure.Http(HttpStatusCode.Unauthorized, "Session expired"))
        } catch (e: StaleSessionRefreshException) {
            Result.failure(Failure.Transport.Unknown(e))
        } catch (e: Failure) {
            if (e.status == HttpStatusCode.NotFound) {
                if (logoutInProgress || epoch != sessionEpoch) {
                    Result.failure(Failure.Transport.Unknown(IllegalStateException("Session changed")))
                } else {
                    Result.success(Unit)
                }
            } else {
                if (e.status == HttpStatusCode.Unauthorized) {
                    handleSessionExpired(expectedSessionEpoch = epoch)
                }
                Result.failure(e)
            }
        } catch (e: Exception) {
            Result.failure(Failure.Transport.Unknown(e))
        }
    }

    override fun consumeNotice(noticeId: Long?) {
        if (noticeId == null) {
            _notice.value = null
            return
        }
        val current = _notice.value
        if (current?.id == noticeId) {
            _notice.compareAndSet(current, null)
        }
    }

    private suspend fun authenticate(request: suspend () -> AuthResponse): AuthActionResult =
        authOperationMutex.withLock {
            if (_authState.value is AuthState.Authenticated) {
                return@withLock AuthActionResult.Failed(
                    Failure.Transport.Unknown(IllegalStateException("Already authenticated")),
                )
            }
            if (pendingAccountSwitch != null) {
                cancelAccountSwitchInternal(revoke = true)
            }
            val response =
                try {
                    request()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Failure) {
                    return@withLock AuthActionResult.Failed(e)
                } catch (e: Exception) {
                    return@withLock AuthActionResult.Failed(Failure.Transport.Unknown(e))
                }
            val lastUserId: String?
            val hasAccountData: Boolean
            try {
                lastUserId = ensureLastUserIdInitialized()
                hasAccountData = accountDataChecker.snapshot().hasAccountData
            } catch (e: CancellationException) {
                abortPendingSession()
                throw e
            } catch (e: Exception) {
                abortPendingSession()
                return@withLock AuthActionResult.Failed(Failure.Transport.Unknown(e))
            }
            if (hasAccountData && lastUserId != response.userId) {
                try {
                    // Keep the old committed session out of reach while the switch is pending.
                    sessionTokens.clearCommittedTokens()
                    clearCachedTokensBestEffort()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Stale committed tokens are still cleared on cancel/confirm.
                }
                val unownedLocalData = lastUserId == null
                stateMutex.withLock {
                    pendingSwitch.value =
                        PendingAccountSwitch(
                            userId = response.userId,
                            username = response.username,
                            unownedLocalData = unownedLocalData,
                        )
                }
                return@withLock AuthActionResult.AccountSwitchRequired(
                    userId = response.userId,
                    username = response.username,
                    unownedLocalData = unownedLocalData,
                )
            }
            activateSession(response.userId, response.username)
        }

    private suspend fun activateSession(
        userId: String,
        username: String,
        awaitProfile: Boolean = true,
    ): AuthActionResult {
        if (!sessionTokens.hasPendingTokens) {
            clearCachedTokensBestEffort()
            stateMutex.withLock {
                clearStoredAuth(clearProfile = true)
                pendingSwitch.value = null
                if (_authState.value !is AuthState.Authenticated) {
                    setAuthState(AuthState.LoggedOut)
                }
            }
            return AuthActionResult.Failed(
                Failure.Transport.Unknown(IllegalStateException("No pending session")),
            )
        }
        val previousLastUserId =
            try {
                accountStateDataSource.getLastUserId()
            } catch (e: CancellationException) {
                abortPendingSession()
                throw e
            } catch (e: Exception) {
                abortPendingSession()
                return AuthActionResult.Failed(Failure.Transport.Unknown(e))
            }
        val minimal = UserProfile(id = userId, username = username, email = "")
        val identityPersisted =
            try {
                persistSessionIdentity(userId, username, previousLastUserId)
            } catch (e: CancellationException) {
                abortPendingSession()
                throw e
            }
        if (!identityPersisted) {
            abortPendingSession()
            return AuthActionResult.Failed(
                Failure.Transport.Unknown(IllegalStateException("Could not persist account identity")),
            )
        }
        try {
            sessionTokens.commitPendingTokens()
        } catch (e: CancellationException) {
            withContext(NonCancellable) { restoreIdentityAfterFailure(previousLastUserId) }
            abortPendingSession()
            throw e
        } catch (e: Exception) {
            withContext(NonCancellable) { restoreIdentityAfterFailure(previousLastUserId) }
            abortPendingSession()
            return AuthActionResult.Failed(Failure.Transport.Unknown(e))
        }
        clearCachedTokensBestEffort()
        beginAuthenticated(minimal, ProfileSyncState.Refreshing)
        recordRecentAccount(username)
        if (!awaitProfile) {
            val epoch = sessionEpoch
            backgroundScope.launch {
                refreshProfileInternal(expectedEpoch = epoch, force = false)
            }
            return AuthActionResult.Success
        }
        return when (refreshProfileAfterActivation()) {
            ProfileRefreshOutcome.Success -> AuthActionResult.Success

            ProfileRefreshOutcome.AlreadyFresh -> AuthActionResult.Success

            ProfileRefreshOutcome.SessionExpired -> AuthActionResult.SessionExpired

            ProfileRefreshOutcome.AccountMismatch -> AuthActionResult.SessionExpired

            is ProfileRefreshOutcome.Failed -> AuthActionResult.Success

            ProfileRefreshOutcome.NotAuthenticated,
            ProfileRefreshOutcome.SessionChanged,
            -> AuthActionResult.Success
        }
    }

    private suspend fun confirmAccountSwitchInternal(clearLocalData: Boolean): AccountSwitchResult {
        val pending =
            pendingAccountSwitch
                ?: return AccountSwitchResult.Failed(
                    Failure.Transport.Unknown(IllegalStateException("No pending account switch")),
                )
        if (!clearLocalData && !pending.unownedLocalData) {
            return AccountSwitchResult.Failed(
                Failure.Transport.Unknown(IllegalStateException("Cannot keep data owned by another account")),
            )
        }
        if (!sessionTokens.hasPendingTokens) {
            clearCachedTokensBestEffort()
            stateMutex.withLock {
                clearStoredAuth(clearProfile = true)
                pendingSwitch.value = null
                if (_authState.value !is AuthState.Authenticated) {
                    setAuthState(AuthState.LoggedOut)
                }
            }
            return AccountSwitchResult.SessionExpired
        }
        syncLifecycleRegistry.stopAndAwait()
        if (clearLocalData) {
            stateMutex.withLock { accountDataGenerationState.value += 1 }
            // Old account data must be cleared before any new-account state is committed.
            try {
                accountDataCleaner.clearAccountData()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return AccountSwitchResult.Failed(Failure.Transport.Unknown(e))
            }
        }
        val minimal = UserProfile(id = pending.userId, username = pending.username, email = "")
        val identityPersisted =
            try {
                persistSessionIdentity(pending.userId, pending.username, previousLastUserId = null)
            } catch (e: CancellationException) {
                abortPendingSession()
                throw e
            }
        if (!identityPersisted) {
            abortPendingSession()
            return AccountSwitchResult.SessionExpired
        }
        try {
            sessionTokens.commitPendingTokens()
        } catch (e: CancellationException) {
            withContext(NonCancellable) { restoreIdentityAfterFailure(previousLastUserId = null) }
            abortPendingSession()
            throw e
        } catch (e: Exception) {
            withContext(NonCancellable) { restoreIdentityAfterFailure(previousLastUserId = null) }
            abortPendingSession()
            return AccountSwitchResult.SessionExpired
        }
        clearCachedTokensBestEffort()
        beginAuthenticated(minimal, ProfileSyncState.Refreshing)
        recordRecentAccount(pending.username)
        return when (refreshProfileAfterActivation()) {
            ProfileRefreshOutcome.Success -> AccountSwitchResult.Confirmed

            ProfileRefreshOutcome.AlreadyFresh -> AccountSwitchResult.Confirmed

            ProfileRefreshOutcome.SessionExpired -> AccountSwitchResult.SessionExpired

            ProfileRefreshOutcome.AccountMismatch -> AccountSwitchResult.SessionExpired

            is ProfileRefreshOutcome.Failed -> AccountSwitchResult.Confirmed

            ProfileRefreshOutcome.NotAuthenticated,
            ProfileRefreshOutcome.SessionChanged,
            -> AccountSwitchResult.Confirmed
        }
    }

    private suspend fun cancelAccountSwitchInternal(revoke: Boolean): AccountSwitchCancelResult {
        if (pendingAccountSwitch == null) return AccountSwitchCancelResult(serverRevoked = true)
        val pendingAccessToken = sessionTokens.pendingAccessToken
        var serverRevoked = true
        if (revoke) {
            clearCachedTokensBestEffort()
            if (pendingAccessToken != null) {
                try {
                    authenticatedApi.revokeStagedSession(pendingAccessToken)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    serverRevoked = false
                }
            } else {
                serverRevoked = false
            }
            clearCachedTokensBestEffort()
        }
        stateMutex.withLock {
            // Also clears any committed tokens from an interrupted confirm.
            clearStoredAuth(clearProfile = true)
            sessionTokens.discardPendingTokens()
            pendingSwitch.value = null
            if (_authState.value is AuthState.Authenticated) {
                setAuthState(AuthState.LoggedOut)
            }
        }
        if (!serverRevoked) {
            setNotice(listOf(AuthNoticeMessage.ACCOUNT_SWITCH_SERVER_SESSION_MAY_REMAIN))
        }
        return AccountSwitchCancelResult(serverRevoked = serverRevoked)
    }

    private suspend fun logoutInternal(clearLocalData: Boolean): LogoutResult {
        logoutInProgressState.value = true
        try {
            val currentProfile =
                (_authState.value as? AuthState.Authenticated)?.profile
                    ?: userDataSource.getProfile()
            var serverRevoked = true
            if (pendingAccountSwitch != null) {
                val cancelResult = cancelAccountSwitchInternal(revoke = true)
                serverRevoked = cancelResult.serverRevoked
            }
            val hadStoredTokens = hasStoredTokens()
            // Stop and join sync before any local cleanup.
            syncLifecycleRegistry.stopAndAwait()
            if (hasStoredTokens()) {
                try {
                    authenticatedApi.logout()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: RefreshTokenExpiredException) {
                    // The server already considers this session invalid.
                } catch (_: Exception) {
                    serverRevoked = false
                }
            } else if (hadStoredTokens) {
                // A concurrent expiry consumed the tokens before revocation; the server session
                // may still be valid, so keep the warning instead of reporting success.
                serverRevoked = false
            }
            currentProfile?.let { recordRecentAccount(it.username, it.avatarUrl) }
            clearCachedTokensBestEffort()
            if (!clearLocalData) {
                try {
                    ensureLastUserIdInitialized()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Local auth clearing must not be blocked by a marker write failure.
                }
            }
            // Advance the epoch and clear local auth under the state lock before account-data
            // cleanup, so a crash cannot restore the session and an in-flight profile/avatar write
            // cannot commit after the profile is cleared.
            stateMutex.withLock {
                sessionEpochState.value += 1
                if (clearLocalData) {
                    accountDataGenerationState.value += 1
                }
                clearStoredAuth(clearProfile = true)
            }
            var localDataCleared = true
            if (clearLocalData) {
                try {
                    accountDataCleaner.clearAccountData()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    localDataCleared = false
                }
            }
            stateMutex.withLock {
                pendingSwitch.value = null
                setAuthState(AuthState.LoggedOut)
            }
            val messages =
                buildList {
                    if (!serverRevoked) add(AuthNoticeMessage.SERVER_SESSION_MAY_REMAIN)
                    if (!localDataCleared) add(AuthNoticeMessage.ACCOUNT_DATA_CLEAR_FAILED)
                }
            if (messages.isNotEmpty()) {
                setNotice(messages)
            }
            return LogoutResult(serverRevoked = serverRevoked, localDataCleared = localDataCleared)
        } finally {
            logoutInProgressState.value = false
        }
    }

    private suspend fun abortPendingSession() {
        withContext(NonCancellable) {
            val pendingAccessToken = sessionTokens.pendingAccessToken
            clearCachedTokensBestEffort()
            if (pendingAccessToken != null) {
                try {
                    authenticatedApi.revokeStagedSession(pendingAccessToken)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best-effort revocation of a session that could not be committed.
                }
            }
            clearCachedTokensBestEffort()
            stateMutex.withLock {
                clearStoredAuth(clearProfile = true)
                sessionTokens.discardPendingTokens()
                pendingSwitch.value = null
                if (_authState.value is AuthState.Authenticated) {
                    setAuthState(AuthState.LoggedOut)
                }
            }
        }
    }

    /**
     * Persists the new account identity before the session tokens are committed, so a crash
     * between the two writes cannot pair the new tokens with the previous account's cached
     * profile. On failure the previous identity is restored.
     */
    private suspend fun persistSessionIdentity(
        userId: String,
        username: String,
        previousLastUserId: String?,
    ): Boolean {
        val minimal = UserProfile(id = userId, username = username, email = "")
        return try {
            accountStateDataSource.setLastUserId(userId)
            userDataSource.replaceProfile(minimal)
            true
        } catch (e: CancellationException) {
            withContext(NonCancellable) { restoreIdentityAfterFailure(previousLastUserId) }
            throw e
        } catch (_: Exception) {
            withContext(NonCancellable) { restoreIdentityAfterFailure(previousLastUserId) }
            false
        }
    }

    private suspend fun restoreIdentityAfterFailure(previousLastUserId: String?) {
        try {
            userDataSource.clearProfile()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Identity rollback is best-effort; aborting the session still clears auth state.
        }
        try {
            if (previousLastUserId == null) {
                accountStateDataSource.clearLastUserId()
            } else {
                accountStateDataSource.setLastUserId(previousLastUserId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Identity rollback is best-effort; aborting the session still clears auth state.
        }
    }

    private suspend fun refreshProfileInternal(
        expectedEpoch: Long?,
        force: Boolean,
    ): ProfileRefreshOutcome {
        val outcome = refreshProfileLocked(expectedEpoch, force)
        if (outcome == ProfileRefreshOutcome.Success) {
            _userProfile.value?.let { recordRecentAccount(it.username, it.avatarUrl) }
            syncRegistryProfile(_userProfile.value)
        }
        return outcome
    }

    private suspend fun syncRegistryProfile(profile: UserProfile?) {
        val repository = localAccountRepository ?: return
        if (profile == null) return
        try {
            repository.upsert(
                profile = profile,
                now = Clock.System.now().toEpochMilliseconds(),
                touchLastUsed = false,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The registry display snapshot is best-effort; auth state remains authoritative.
        }
    }

    private suspend fun refreshProfileLocked(
        expectedEpoch: Long?,
        force: Boolean,
    ): ProfileRefreshOutcome =
        profileRefreshMutex.withLock {
            val epoch = expectedEpoch ?: sessionEpoch
            if (logoutInProgress) {
                return@withLock ProfileRefreshOutcome.SessionChanged
            }
            val currentState = _authState.value
            if (currentState !is AuthState.Authenticated) {
                return@withLock ProfileRefreshOutcome.NotAuthenticated
            }
            if (epoch != sessionEpoch) {
                return@withLock ProfileRefreshOutcome.SessionChanged
            }
            if (!force && isProfileFreshLocked(epoch, currentState)) {
                return@withLock ProfileRefreshOutcome.AlreadyFresh
            }
            val previousSync = currentState.profileSync
            updateProfileSyncIfCurrent(epoch, ProfileSyncState.Refreshing)
            val response: UserResponse =
                try {
                    authenticatedApi.getProfile()
                } catch (e: CancellationException) {
                    restoreProfileSyncOnCancellation(epoch, previousSync, e)
                    throw e
                } catch (e: RefreshTokenExpiredException) {
                    expireIfCurrent(epoch, e.refreshToken)
                    return@withLock ProfileRefreshOutcome.SessionExpired
                } catch (e: StaleSessionRefreshException) {
                    val failure = Failure.Transport.Unknown(e)
                    if (epoch != sessionEpoch) return@withLock ProfileRefreshOutcome.SessionChanged
                    updateProfileSyncIfCurrent(epoch, ProfileSyncState.Error(failure))
                    return@withLock ProfileRefreshOutcome.Failed(failure)
                } catch (e: Failure) {
                    if (e.status == HttpStatusCode.Unauthorized || e.status == HttpStatusCode.Forbidden) {
                        expireIfCurrent(epoch)
                        return@withLock ProfileRefreshOutcome.SessionExpired
                    }
                    updateProfileSyncIfCurrent(epoch, e.toProfileSyncState())
                    return@withLock ProfileRefreshOutcome.Failed(e)
                } catch (e: Exception) {
                    val failure = Failure.Transport.Unknown(e)
                    updateProfileSyncIfCurrent(epoch, ProfileSyncState.Error(failure))
                    return@withLock ProfileRefreshOutcome.Failed(failure)
                }
            var outcome: ProfileRefreshOutcome = ProfileRefreshOutcome.SessionChanged
            var clearCached = false
            stateMutex.withLock {
                if (logoutInProgress || _authState.value !is AuthState.Authenticated || epoch != sessionEpoch) {
                    outcome = ProfileRefreshOutcome.SessionChanged
                    return@withLock
                }
                val profile = response.toProfile()
                val lastUserId =
                    try {
                        ensureLastUserIdInitialized()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val failure = Failure.Transport.Unknown(e)
                        updateProfileSyncLocked(epoch, ProfileSyncState.Error(failure))
                        outcome = ProfileRefreshOutcome.Failed(failure)
                        return@withLock
                    }
                val hasAccountData =
                    try {
                        accountDataChecker.snapshot().hasAccountData
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val failure = Failure.Transport.Unknown(e)
                        updateProfileSyncLocked(epoch, ProfileSyncState.Error(failure))
                        outcome = ProfileRefreshOutcome.Failed(failure)
                        return@withLock
                    }
                if (hasAccountData && (lastUserId == null || lastUserId != profile.id)) {
                    clearStoredAuth(clearProfile = true)
                    pendingSwitch.value = null
                    sessionEpochState.value += 1
                    setAuthState(AuthState.LoggedOut)
                    syncLifecycleRegistry.stop()
                    clearCached = true
                    outcome = ProfileRefreshOutcome.AccountMismatch
                    return@withLock
                }
                try {
                    if (lastUserId == null || lastUserId != profile.id) {
                        accountStateDataSource.setLastUserId(profile.id)
                    }
                    userDataSource.saveProfile(profile)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val failure = Failure.Transport.Unknown(e)
                    updateProfileSyncLocked(epoch, ProfileSyncState.Error(failure))
                    outcome = ProfileRefreshOutcome.Failed(failure)
                    return@withLock
                }
                updateAuthenticatedLocked(profile, ProfileSyncState.Synced)
                markProfileFreshLocked(epoch)
                outcome = ProfileRefreshOutcome.Success
            }
            if (clearCached) clearCachedTokensBestEffort()
            outcome
        }

    private fun isProfileFreshLocked(
        epoch: Long,
        state: AuthState.Authenticated,
    ): Boolean {
        if (state.profile == null || state.profileSync !is ProfileSyncState.Synced) return false
        if (profileFetchedAtSessionEpoch != epoch) return false
        val fetchedAt = profileFetchedAtMillis ?: return false
        val age = nowMillis() - fetchedAt
        return age in 0 until PROFILE_FRESHNESS_TTL_MILLIS
    }

    private fun markProfileFreshLocked(epoch: Long) {
        profileFetchedAtMillis = nowMillis()
        profileFetchedAtSessionEpoch = epoch
    }

    private suspend fun invalidateProfileFreshness(expectedEpoch: Long) {
        profileRefreshMutex.withLock {
            clearProfileFreshnessLocked(expectedEpoch)
        }
    }

    private fun clearProfileFreshnessLocked(expectedEpoch: Long? = null) {
        if (expectedEpoch != null && expectedEpoch != sessionEpoch) return
        profileFetchedAtMillis = null
        profileFetchedAtSessionEpoch = null
    }

    private fun Throwable.isUncertainProfileMutationFailure(): Boolean =
        when (this) {
            is Failure.Http -> status.value >= 500 || status == HttpStatusCode.RequestTimeout
            is Failure.Transport -> true
            is RefreshTokenExpiredException -> false
            else -> true
        }

    private suspend fun handleSessionExpired(
        failedRefreshToken: String? = null,
        expectedSessionEpoch: Long? = null,
    ) {
        withContext(NonCancellable) {
            var expiredProfile: UserProfile? = null
            stateMutex.withLock {
                if (logoutInProgress) return@withLock
                val current = _authState.value
                if (current is AuthState.Expired) return@withLock
                if (pendingAccountSwitch != null) return@withLock
                if (expectedSessionEpoch != null && expectedSessionEpoch != sessionEpoch) return@withLock
                if (current !is AuthState.Authenticated && sessionTokens.hasPendingTokens) return@withLock
                val currentRefresh = sessionTokens.refreshToken
                if (failedRefreshToken != null && currentRefresh != null && currentRefresh != failedRefreshToken) {
                    return@withLock
                }
                if (current !is AuthState.Authenticated && !hasStoredTokens()) return@withLock
                val cachedProfile =
                    try {
                        userDataSource.getProfile()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                val currentProfile = (current as? AuthState.Authenticated)?.profile ?: cachedProfile
                val username = currentProfile?.username
                expiredProfile = currentProfile
                try {
                    ensureLastUserIdInitialized()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Expiry must still complete if the owner marker cannot be written.
                }
                // Stopping sync can cancel the caller's job; this block must still finish.
                syncLifecycleRegistry.stop()
                clearCachedTokensBestEffort()
                clearStoredAuth(clearProfile = true)
                pendingSwitch.value = null
                sessionEpochState.value += 1
                val eventId = ++expiredEventId
                setAuthState(
                    AuthState.Expired(
                        lastUsername = username,
                        sessionExpiredEventId = eventId,
                    ),
                )
            }
            expiredProfile?.let { recordRecentAccount(it.username, it.avatarUrl) }
        }
    }

    private suspend fun expireIfCurrent(
        epoch: Long,
        failedRefreshToken: String? = null,
    ) {
        handleSessionExpired(
            failedRefreshToken = failedRefreshToken,
            expectedSessionEpoch = epoch,
        )
    }

    private suspend fun restoreProfileSyncOnCancellation(
        epoch: Long,
        previous: ProfileSyncState,
        cause: CancellationException,
    ) {
        withContext(NonCancellable) {
            stateMutex.withLock {
                if (epoch != sessionEpoch || _authState.value !is AuthState.Authenticated) return@withLock
                val fallback =
                    if (previous is ProfileSyncState.Refreshing) {
                        ProfileSyncState.Error(Failure.Transport.Unknown(cause))
                    } else {
                        previous
                    }
                updateProfileSyncLocked(epoch, fallback)
            }
        }
    }

    private suspend fun ensureLastUserIdInitialized(): String? {
        var lastUserId = accountStateDataSource.getLastUserId()
        if (lastUserId == null) {
            val cachedProfile = userDataSource.getProfile()
            if (cachedProfile != null) {
                accountStateDataSource.setLastUserId(cachedProfile.id)
                lastUserId = cachedProfile.id
            }
        }
        return lastUserId
    }

    private suspend fun loadRecentAccountsBestEffort() {
        try {
            _recentAccounts.value = recentAccountsDataSource.accounts.first()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Login history is non-critical; keep the current snapshot.
        }
    }

    private suspend fun recordRecentAccount(
        username: String,
        avatarUrl: String? = null,
    ) {
        val trimmed = username.trim()
        if (trimmed.isEmpty()) return
        try {
            _recentAccounts.value = recentAccountsDataSource.record(trimmed, avatarUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Login history must never block authentication or logout.
        }
    }

    private suspend fun clearStoredAuth(clearProfile: Boolean) {
        try {
            sessionTokens.clearTokens()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Storage cleanup is best-effort; state still transitions.
        }
        if (clearProfile) {
            try {
                userDataSource.clearProfile()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Storage cleanup is best-effort; state still transitions.
            }
        }
    }

    private suspend fun clearCachedTokensBestEffort() {
        try {
            authenticatedApi.clearCachedTokens()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The cached token holder is an optimization; storage is the source of truth.
        }
    }

    private fun hasStoredTokens(): Boolean =
        sessionTokens.accessToken != null || sessionTokens.refreshToken != null

    private suspend fun beginAuthenticated(
        profile: UserProfile?,
        sync: ProfileSyncState,
    ) {
        stateMutex.withLock {
            beginAuthenticatedLocked(profile, sync)
        }
    }

    private fun beginAuthenticatedLocked(
        profile: UserProfile?,
        sync: ProfileSyncState,
    ) {
        sessionEpochState.value += 1
        pendingSwitch.value = null
        _notice.value = null
        setAuthState(
            AuthState.Authenticated(
                profile = profile,
                profileSync = sync,
                sessionEpoch = sessionEpoch,
            ),
        )
    }

    private fun updateAuthenticatedLocked(
        profile: UserProfile?,
        sync: ProfileSyncState,
    ) {
        val current = _authState.value
        if (current is AuthState.Authenticated) {
            setAuthState(current.copy(profile = profile, profileSync = sync))
        }
    }

    private suspend fun updateProfileSyncIfCurrent(
        epoch: Long,
        sync: ProfileSyncState,
    ) {
        stateMutex.withLock {
            updateProfileSyncLocked(epoch, sync)
        }
    }

    private fun updateProfileSyncLocked(
        epoch: Long,
        sync: ProfileSyncState,
    ) {
        if (epoch != sessionEpoch) return
        val current = _authState.value
        if (current is AuthState.Authenticated) {
            setAuthState(current.copy(profileSync = sync))
        }
    }

    private suspend fun refreshProfileAfterActivation(): ProfileRefreshOutcome {
        val epoch = sessionEpoch
        return backgroundScope.async { refreshProfileInternal(expectedEpoch = epoch, force = false) }.await()
    }

    private fun setAuthState(state: AuthState) {
        _authState.value = state
        val profile = (state as? AuthState.Authenticated)?.profile
        _userProfile.value = profile
        _userState.value =
            when (state) {
                is AuthState.Authenticated -> {
                    UserState(
                        isLoggedIn = true,
                        userId = profile?.id,
                        username = profile?.username,
                    )
                }

                is AuthState.Expired -> {
                    UserState(isLoggedIn = false, username = state.lastUsername)
                }

                AuthState.LoggedOut -> {
                    UserState()
                }
            }
    }

    private fun setNotice(messages: List<AuthNoticeMessage>) {
        if (messages.isEmpty()) return
        val id = noticeIdState.value + 1
        noticeIdState.value = id
        _notice.value = AuthNotice(id = id, messages = messages)
    }

    private fun UserResponse.toProfile(): UserProfile =
        UserProfile(
            id = id,
            username = username,
            email = email,
            nickname = nickname,
            avatarUrl = avatarUrl,
            createdAt = createdAt,
            emailVerifiedAt = emailVerifiedAt,
            passwordUpdatedAt = passwordUpdatedAt,
            passwordStrength = passwordStrength?.name,
        )

    private fun Failure.toProfileSyncState(): ProfileSyncState =
        when (this) {
            is Failure.Transport.Network, is Failure.Transport.Timeout -> ProfileSyncState.Offline(this)
            else -> ProfileSyncState.Error(this)
        }

    /**
     * Older servers do not include [SessionResponse.isCurrent]. The access token still carries
     * the current session id, so use it as a UI fallback without trusting it for authorization.
     */
    private suspend fun currentSessionIdFromAccessToken(): String? {
        val token = sessionTokens.currentTokens()?.accessToken ?: return null
        val payload = token.split('.').getOrNull(1) ?: return null
        return try {
            val padded = payload.padEnd((payload.length + 3) / 4 * 4, '=')
            val json = Base64.UrlSafe.decode(padded).decodeToString()
            Json.parseToJsonElement(json).jsonObject["sid"]?.jsonPrimitive?.contentOrNull
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private data class PendingAccountSwitch(
        val userId: String,
        val username: String,
        val unownedLocalData: Boolean,
    )

    private data class PendingVerification(
        val userId: String,
        val username: String,
    )

    private sealed interface ProfileRefreshOutcome {
        data object Success : ProfileRefreshOutcome

        data object AlreadyFresh : ProfileRefreshOutcome

        data object SessionExpired : ProfileRefreshOutcome

        data object NotAuthenticated : ProfileRefreshOutcome

        data object SessionChanged : ProfileRefreshOutcome

        data object AccountMismatch : ProfileRefreshOutcome

        data class Failed(val failure: Failure) : ProfileRefreshOutcome
    }
}
