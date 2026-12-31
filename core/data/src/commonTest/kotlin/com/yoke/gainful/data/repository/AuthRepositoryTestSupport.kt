package com.yoke.gainful.data.repository

import androidx.datastore.core.DataStore
import com.yoke.gainful.api.rest.AuthResponse
import com.yoke.gainful.api.rest.AvatarHistoryResponse
import com.yoke.gainful.api.rest.ChangePasswordRequest
import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.api.rest.LoginRequest
import com.yoke.gainful.api.rest.RefreshTokenResponse
import com.yoke.gainful.api.rest.RegisterRequest
import com.yoke.gainful.api.rest.RegisterStartRequest
import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.api.rest.ResendCodeRequest
import com.yoke.gainful.api.rest.SessionResponse
import com.yoke.gainful.api.rest.UpdateProfileRequest
import com.yoke.gainful.api.rest.UserResponse
import com.yoke.gainful.api.rest.VerifyCodeRequest
import com.yoke.gainful.data.account.AccountDataChecker
import com.yoke.gainful.data.account.AccountDataSnapshot
import com.yoke.gainful.data.device.DeviceInfoProvider
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.AccountVerificationResult
import com.yoke.gainful.datastore.AccountStateDataSource
import com.yoke.gainful.datastore.UserDataSource
import com.yoke.gainful.file.AvatarStore
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.network.server.AuthenticatedApi
import com.yoke.gainful.network.server.PublicApi
import com.yoke.gainful.network.server.SessionExpiryNotifier
import com.yoke.gainful.network.server.SessionTokenPair
import com.yoke.gainful.network.server.SessionTokens
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.UserProfileProto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Clock

internal class TestEnv(
    val dataStore: InMemoryDataStore,
    val sessionTokens: FakeSessionTokens,
    val publicApi: FakePublicApi,
    val authenticatedApi: FakeAuthenticatedApi,
    val userDataSource: UserDataSource,
    val accountStateDataSource: AccountStateDataSource,
    val checker: FakeAccountDataChecker,
    val syncLifecycle: FakeSyncLifecycle,
    val registry: SyncLifecycleRegistry,
    val notifier: SessionExpiryNotifier,
    val deviceInfoProvider: FakeDeviceInfoProvider,
    val repository: AuthRepositoryImpl,
)

internal fun createTestEnv(
    backgroundScope: CoroutineScope,
    dataStore: InMemoryDataStore = InMemoryDataStore(),
    nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    avatarStore: AvatarStore? = null,
): TestEnv {
    val sessionTokens = FakeSessionTokens()
    val publicApi = FakePublicApi(sessionTokens)
    val authenticatedApi = FakeAuthenticatedApi()
    val userDataSource = UserDataSource(dataStore)
    val accountStateDataSource = AccountStateDataSource(dataStore)
    val checker = FakeAccountDataChecker()
    val syncLifecycle = FakeSyncLifecycle()
    val registry = SyncLifecycleRegistry().apply { lifecycle = syncLifecycle }
    val notifier = SessionExpiryNotifier()
    val deviceInfoProvider = FakeDeviceInfoProvider()
    val repository =
        AuthRepositoryImpl(
            publicApi = publicApi,
            authenticatedApi = authenticatedApi,
            sessionTokens = sessionTokens,
            sessionExpiryNotifier = notifier,
            userDataSource = userDataSource,
            accountStateDataSource = accountStateDataSource,
            accountDataChecker = checker,
            syncLifecycleRegistry = registry,
            deviceInfoProvider = deviceInfoProvider,
            avatarStore = avatarStore,
            backgroundScope = backgroundScope,
            nowMillis = nowMillis,
        )
    return TestEnv(
        dataStore = dataStore,
        sessionTokens = sessionTokens,
        publicApi = publicApi,
        authenticatedApi = authenticatedApi,
        userDataSource = userDataSource,
        accountStateDataSource = accountStateDataSource,
        checker = checker,
        syncLifecycle = syncLifecycle,
        registry = registry,
        notifier = notifier,
        deviceInfoProvider = deviceInfoProvider,
        repository = repository,
    )
}

internal suspend fun TestEnv.seedProfile(
    id: String,
    username: String,
    email: String = "$username@example.com",
    nickname: String? = null,
    avatarUrl: String? = null,
) {
    userDataSource.saveProfile(
        UserProfile(
            id = id,
            username = username,
            email = email,
            nickname = nickname,
            avatarUrl = avatarUrl,
        ),
    )
}

internal fun TestEnv.seedTokens(
    access: String = "access-token",
    refresh: String = "refresh-token",
) {
    sessionTokens.access = access
    sessionTokens.refresh = refresh
}

internal fun TestEnv.seedProfileProto(
    id: String,
    username: String,
) {
    dataStore.setInitial(
        dataStore.current.copy(
            user_profile = UserProfileProto(id = id, username = username),
        ),
    )
}

internal suspend fun TestEnv.signIn(
    identifier: String = "alice",
    password: String = "password1",
): AccountSessionResult {
    val verification = repository.verifyAccount(identifier, password)
    if (verification is AccountVerificationResult.Failed) {
        return AccountSessionResult.Failed(verification.failure)
    }
    val result = repository.commitVerifiedAccount()
    if (result is AccountSessionResult.Success) {
        repository.refreshProfileIfStale()
    }
    return result
}

internal class InMemoryDataStore(
    initial: GainfulDataProto = GainfulDataProto(),
) : DataStore<GainfulDataProto> {
    private val state = MutableStateFlow(initial)
    val current: GainfulDataProto get() = state.value
    var failUpdateWhen: ((GainfulDataProto) -> Boolean)? = null
    override val data: Flow<GainfulDataProto> = state

    fun setInitial(value: GainfulDataProto) {
        state.value = value
    }

    override suspend fun updateData(
        transform: suspend (t: GainfulDataProto) -> GainfulDataProto,
    ): GainfulDataProto {
        val updated = transform(state.value)
        if (failUpdateWhen?.invoke(updated) == true) {
            error("injected datastore update failure")
        }
        state.value = updated
        return updated
    }
}

internal class FakeSessionTokens : SessionTokens {
    var access: String? = null
    var refresh: String? = null
    var pendingAccess: String? = null
    var pendingRefresh: String? = null
    var commitCalls = 0
        private set
    var discardCalls = 0
        private set

    override val hasPendingTokens: Boolean
        get() = pendingAccess != null || pendingRefresh != null

    override val pendingAccessToken: String?
        get() = pendingAccess

    override val accessToken: String?
        get() = access

    override val refreshToken: String?
        get() = refresh

    override suspend fun currentTokens(): SessionTokenPair? {
        val currentAccess = access ?: return null
        return SessionTokenPair(currentAccess, refresh.orEmpty())
    }

    override suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
    ) {
        if (!hasPendingTokens) {
            access = accessToken
            refresh = refreshToken
        }
    }

    override suspend fun savePendingTokens(
        accessToken: String,
        refreshToken: String,
    ) {
        pendingAccess = accessToken
        pendingRefresh = refreshToken
    }

    override suspend fun commitPendingTokens() {
        commitCalls++
        if (!hasPendingTokens) return
        access = pendingAccess
        refresh = pendingRefresh
        pendingAccess = null
        pendingRefresh = null
    }

    override suspend fun discardPendingTokens() {
        discardCalls++
        pendingAccess = null
        pendingRefresh = null
    }

    override suspend fun rotateTokens(
        expectedRefreshToken: String,
        accessToken: String,
        refreshToken: String,
    ): Boolean {
        if (hasPendingTokens || refresh != expectedRefreshToken) return false
        access = accessToken
        refresh = refreshToken
        return true
    }

    override suspend fun clearCommittedTokensIfCurrent(expectedRefreshToken: String): Boolean {
        return when {
            refresh == expectedRefreshToken -> {
                access = null
                refresh = null
                true
            }

            refresh != null -> {
                false
            }

            hasPendingTokens -> {
                false
            }

            else -> {
                access = null
                refresh = null
                true
            }
        }
    }

    override suspend fun clearCommittedTokens() {
        access = null
        refresh = null
    }

    override suspend fun clearTokens() {
        access = null
        refresh = null
        pendingAccess = null
        pendingRefresh = null
    }
}

internal class FakePublicApi(
    private val sessionTokens: FakeSessionTokens,
) : PublicApi {
    var loginResponse: AuthResponse? = AuthResponse("access", "refresh", "user-1", "alice")
    var registerResponse: AuthResponse? = AuthResponse("access", "refresh", "user-2", "bob")
    var loginFailure: Throwable? = null
    var registerFailure: Throwable? = null
    var startRegistrationResponse =
        RegisterStartResponse(
            challengeId = "challenge-1",
            maskedEmail = "b••••@example.com",
            expiresAt = 1_700_000_600_000L,
            resendAfterSeconds = 60,
        )
    var startRegistrationFailure: Throwable? = null
    var verifyRegistrationResponse = AuthResponse("reg-access", "reg-refresh", "user-2", "bob")
    var verifyRegistrationFailure: Throwable? = null
    var resendRegistrationFailure: Throwable? = null
    var loginCalls = 0
        private set
    var registerCalls = 0
        private set
    var logoutCalls = 0
        private set
    var downloadAvatarCalls = 0
        private set
    var downloadAvatarFailure: Throwable? = null
    var downloadedAvatarBytes = byteArrayOf(4, 5, 6)
    var lastLoginRequest: LoginRequest? = null
        private set
    var lastRegisterRequest: RegisterRequest? = null
        private set
    var startRegistrationCalls = 0
        private set
    var verifyRegistrationCalls = 0
        private set
    var resendRegistrationCalls = 0
        private set

    override suspend fun register(request: RegisterRequest): AuthResponse {
        registerCalls++
        lastRegisterRequest = request
        registerFailure?.let { throw it }
        val response = checkNotNull(registerResponse)
        sessionTokens.savePendingTokens(response.accessToken, response.refreshToken)
        return response
    }

    override suspend fun startRegistration(request: RegisterStartRequest): RegisterStartResponse {
        startRegistrationCalls++
        startRegistrationFailure?.let { throw it }
        return startRegistrationResponse
    }

    override suspend fun verifyRegistration(request: VerifyCodeRequest): AuthResponse {
        verifyRegistrationCalls++
        verifyRegistrationFailure?.let { throw it }
        val response = verifyRegistrationResponse
        sessionTokens.savePendingTokens(response.accessToken, response.refreshToken)
        return response
    }

    override suspend fun resendRegistration(request: ResendCodeRequest): RegisterStartResponse {
        resendRegistrationCalls++
        resendRegistrationFailure?.let { throw it }
        return startRegistrationResponse
    }

    override suspend fun login(request: LoginRequest): AuthResponse {
        loginCalls++
        lastLoginRequest = request
        loginFailure?.let { throw it }
        val response = checkNotNull(loginResponse)
        sessionTokens.savePendingTokens(response.accessToken, response.refreshToken)
        return response
    }

    override suspend fun refreshToken(refreshToken: String): RefreshTokenResponse =
        RefreshTokenResponse("rotated-access", "rotated-refresh")

    override suspend fun logout() {
        logoutCalls++
        sessionTokens.clearTokens()
    }

    override suspend fun downloadAvatar(avatarUrl: String): ByteArray {
        downloadAvatarCalls++
        downloadAvatarFailure?.let { throw it }
        return downloadedAvatarBytes
    }
}

internal class FakeAvatarStore : AvatarStore {
    var saveCalls = 0
        private set
    var clearCalls = 0
        private set
    val deletedAccountIds = mutableListOf<String>()
    var savedAccountId: String? = null
        private set
    var savedUrl: String? = null
        private set
    var savedBytes: ByteArray? = null
        private set

    override fun localUri(accountId: String?, avatarUrl: String?): String? =
        if (savedAccountId == accountId && savedUrl == avatarUrl && avatarUrl != null) {
            "file:///avatar.jpg"
        } else {
            null
        }

    override suspend fun save(accountId: String, avatarUrl: String, bytes: ByteArray): Boolean {
        saveCalls++
        savedAccountId = accountId
        savedUrl = avatarUrl
        savedBytes = bytes.copyOf()
        return true
    }

    override suspend fun clearAvatar(accountId: String) {
        clearCalls++
        if (savedAccountId == accountId) {
            savedAccountId = null
            savedUrl = null
            savedBytes = null
        }
    }

    override suspend fun deleteAccount(accountId: String) {
        deletedAccountIds += accountId
        if (savedAccountId == accountId) {
            savedAccountId = null
            savedUrl = null
            savedBytes = null
        }
    }
}

internal class FakeDeviceInfoProvider(
    var device: DeviceInfo =
        DeviceInfo(
            installationId = "3f2a1c9e-7b4d-4a6e-9c2f-1d8e5b7a6c40",
            platform = "android",
            model = "Test Device",
            osVersion = "15",
            appVersion = "1.3.5",
        ),
    var failure: Throwable? = null,
) : DeviceInfoProvider {
    var calls = 0
        private set

    override suspend fun current(): DeviceInfo {
        calls++
        failure?.let { throw it }
        return device
    }
}

internal class FakeAuthenticatedApi : AuthenticatedApi {
    var profileResponse =
        UserResponse(
            id = "user-1",
            username = "alice",
            email = "alice@example.com",
            nickname = "Alice",
            avatarUrl = "/avatars/alice.png",
            createdAt = 0L,
        )
    var profileFailure: Throwable? = null
    var profileResponder: (suspend () -> UserResponse)? = null
    var updateProfileResponse: UserResponse? = null
    var updateProfileFailure: Throwable? = null
    var verifyCurrentEmailResponse: UserResponse? = null
    var verifyCurrentEmailFailure: Throwable? = null
    var changePasswordFailure: Throwable? = null
    var logoutFailure: Throwable? = null
    var logoutResponder: (suspend () -> Unit)? = null
    var sessionsResponse: List<SessionResponse> = emptyList()
    var getSessionsFailure: Throwable? = null
    var revokeSessionFailure: Throwable? = null
    var revokeStagedSessionFailure: Throwable? = null
    var commitWebSessionFailure: Throwable? = null
    val revokedSessionIds = mutableListOf<String>()
    val revokedAccessTokens = mutableListOf<String>()
    val committedAccessTokens = mutableListOf<String>()
    var avatarFailure: Throwable? = null
    var avatarResponder: (suspend () -> String)? = null
    var avatarUrl = "/avatars/avatar.png"
    var avatarHistoryResponse = AvatarHistoryResponse(currentAvatarUrl = null, items = emptyList())
    var avatarHistoryFailure: Throwable? = null
    var restoreAvatarFailure: Throwable? = null
    var restoreAvatarResponder: (suspend () -> String)? = null
    var restoredAvatarUrl = "/avatars/restored.png"
    var getProfileCalls = 0
        private set
    var updateProfileCalls = 0
        private set
    var lastUpdateProfileRequest: UpdateProfileRequest? = null
        private set
    var logoutCalls = 0
        private set
    var getSessionsCalls = 0
        private set
    var revokeSessionCalls = 0
        private set
    var getAvatarHistoryCalls = 0
        private set
    var restoreAvatarCalls = 0
        private set
    var lastRestoredFileId: String? = null
        private set
    var clearCachedCalls = 0
        private set

    override suspend fun getProfile(): UserResponse {
        getProfileCalls++
        profileResponder?.let { return it() }
        profileFailure?.let { throw it }
        return profileResponse
    }

    override suspend fun updateProfile(request: UpdateProfileRequest): UserResponse {
        updateProfileCalls++
        lastUpdateProfileRequest = request
        updateProfileFailure?.let { throw it }
        return updateProfileResponse ?: getProfile()
    }

    override suspend fun verifyCurrentEmail(request: VerifyCodeRequest): UserResponse {
        verifyCurrentEmailFailure?.let { throw it }
        return verifyCurrentEmailResponse ?: error("Not implemented")
    }

    override suspend fun changePassword(request: ChangePasswordRequest) {
        changePasswordFailure?.let { throw it }
    }

    override suspend fun uploadAvatar(
        imageBytes: ByteArray,
        fileName: String,
    ): String {
        avatarFailure?.let { throw it }
        avatarResponder?.let { return it() }
        return avatarUrl
    }

    override suspend fun getAvatarHistory(): AvatarHistoryResponse {
        getAvatarHistoryCalls++
        avatarHistoryFailure?.let { throw it }
        return avatarHistoryResponse
    }

    override suspend fun restoreAvatar(fileId: String): String {
        restoreAvatarCalls++
        lastRestoredFileId = fileId
        restoreAvatarFailure?.let { throw it }
        restoreAvatarResponder?.let { return it() }
        return restoredAvatarUrl
    }

    override suspend fun logout() {
        logoutCalls++
        logoutResponder?.invoke()
        logoutFailure?.let { throw it }
    }

    override suspend fun getSessions(): List<SessionResponse> {
        getSessionsCalls++
        getSessionsFailure?.let { throw it }
        return sessionsResponse
    }

    override suspend fun revokeSession(sessionId: String) {
        revokeSessionCalls++
        revokedSessionIds += sessionId
        revokeSessionFailure?.let { throw it }
    }

    override suspend fun revokeStagedSession(accessToken: String) {
        revokedAccessTokens += accessToken
        revokeStagedSessionFailure?.let { throw it }
    }

    override suspend fun commitWebSession(accessToken: String) {
        committedAccessTokens += accessToken
        commitWebSessionFailure?.let { throw it }
    }

    override suspend fun clearCachedTokens() {
        clearCachedCalls++
    }
}

internal class FakeAccountDataChecker(
    var snapshot: AccountDataSnapshot = AccountDataSnapshot(),
) : AccountDataChecker {
    var snapshotCalls = 0
        private set
    var snapshotAction: (suspend () -> AccountDataSnapshot)? = null

    override suspend fun snapshot(): AccountDataSnapshot {
        snapshotCalls++
        return snapshotAction?.invoke() ?: snapshot
    }
}

internal class FakeSyncLifecycle : SyncLifecycle {
    var startCalls = 0
        private set
    var stopCalls = 0
        private set
    var stopAndAwaitCalls = 0
        private set
    var onStop: (() -> Unit)? = null

    override fun startPeriodicSync() {
        startCalls++
    }

    override fun stopPeriodicSync() {
        stopCalls++
        onStop?.invoke()
    }

    override suspend fun stopAndAwait() {
        stopAndAwaitCalls++
        stopPeriodicSync()
    }
}
