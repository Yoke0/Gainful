package com.yoke.gainful.sync

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.PutWatchlistRequest
import com.yoke.gainful.api.rest.WatchlistItemDto
import com.yoke.gainful.api.rest.WatchlistResponse
import com.yoke.gainful.data.repository.AccountSwitchCancelResult
import com.yoke.gainful.data.repository.AccountSwitchResult
import com.yoke.gainful.data.repository.AuthActionResult
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.data.repository.WatchlistSyncScope
import com.yoke.gainful.data.repository.WatchlistSyncScopeProvider
import com.yoke.gainful.data.repository.WatchlistSyncStore
import com.yoke.gainful.model.RecentAccount
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import com.yoke.gainful.model.UserState
import com.yoke.gainful.model.WatchlistEntry
import com.yoke.gainful.model.WatchlistSyncState
import com.yoke.gainful.model.mergeWatchlist
import com.yoke.gainful.network.server.WatchlistApi
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class WatchlistSyncServiceTest {
    @Test
    fun `clean pull applies the server snapshot`() =
        runTest {
            val store = FakeStore(state(local = listOf("a"), base = listOf("a"), baseVersion = 1L))
            val api = FakeWatchlistApi()
            api.getHandler = {
                WatchlistResponse(
                    version = 2L,
                    items = listOf(WatchlistItemDto("a"), WatchlistItemDto("b")),
                    updatedAt = 2_000L,
                )
            }
            val service = service(api, store)

            service.sync()

            val result = store.snapshot()
            assertEquals(1, api.getCalls)
            assertEquals(0, api.putCalls)
            assertEquals(listOf("a", "b"), result.localQuoteIds)
            assertEquals(listOf("a", "b"), result.baseQuoteIds)
            assertEquals(2L, result.baseVersion)
            assertEquals(1_000L, result.lastSyncedAt)
        }

    @Test
    fun `dirty push sends the base version and applies the response`() =
        runTest {
            val store = FakeStore(state(local = listOf("a", "b"), base = listOf("a"), baseVersion = 1L))
            val api = FakeWatchlistApi()
            api.putHandler = { request ->
                WatchlistResponse(version = 2L, items = request.items, updatedAt = 2_000L)
            }
            val service = service(api, store)

            service.sync()

            assertEquals(1, api.putCalls)
            assertEquals(1L, api.putRequests.single().baseVersion)
            assertEquals(listOf("a", "b"), api.putRequests.single().items.map { it.quoteId })
            assertEquals(2L, store.snapshot().baseVersion)
            assertEquals(listOf("a", "b"), store.snapshot().baseQuoteIds)
        }

    @Test
    fun `time-only change is pushed`() =
        runTest {
            val store =
                FakeStore(
                    WatchlistSyncState(
                        localQuoteIds = listOf("a"),
                        localFollowedAt = mapOf("a" to 200L),
                        baseQuoteIds = listOf("a"),
                        baseFollowedAt = mapOf("a" to 100L),
                        baseVersion = 1L,
                        lastSyncedAt = 0L,
                    ),
                )
            val api = FakeWatchlistApi()
            api.putHandler = { request ->
                WatchlistResponse(version = 2L, items = request.items, updatedAt = 2_000L)
            }
            val service = service(api, store)

            service.sync()

            assertEquals(1, api.putCalls)
            assertEquals(200L, api.putRequests.single().items.single().followedAt)
            assertEquals(200L, store.snapshot().baseFollowedAt["a"])
        }

    @Test
    fun `conflict pulls merges and retries with the latest version`() =
        runTest {
            val store = FakeStore(state(local = listOf("a", "b"), base = listOf("a"), baseVersion = 1L))
            val api = FakeWatchlistApi()
            var putAttempts = 0
            api.putHandler = { request ->
                putAttempts += 1
                if (putAttempts == 1) {
                    throw Failure.Http(HttpStatusCode.Conflict, "conflict")
                }
                WatchlistResponse(version = 3L, items = request.items, updatedAt = 3_000L)
            }
            api.getHandler = {
                WatchlistResponse(
                    version = 2L,
                    items = listOf(WatchlistItemDto("a"), WatchlistItemDto("c")),
                    updatedAt = 2_000L,
                )
            }
            val service = service(api, store)

            service.sync()

            assertEquals(2, api.putCalls)
            assertEquals(1, api.getCalls)
            assertEquals(2L, api.putRequests.last().baseVersion)
            assertEquals(listOf("a", "c", "b"), api.putRequests.last().items.map { it.quoteId })
            assertEquals(3L, store.snapshot().baseVersion)
            assertEquals(listOf("a", "c", "b"), store.snapshot().baseQuoteIds)
        }

    @Test
    fun `over-limit list pulls but never pushes`() =
        runTest {
            val local = (1..101).map { "q-$it" }
            val store = FakeStore(state(local = local, base = emptyList(), baseVersion = 0L))
            val api = FakeWatchlistApi()
            api.getHandler = { WatchlistResponse(version = 0L, items = emptyList(), updatedAt = 0L) }
            val service = service(api, store)

            service.sync()

            assertEquals(1, api.getCalls)
            assertEquals(0, api.putCalls)
            assertEquals(101, store.snapshot().localQuoteIds.size)
            assertEquals(emptyList(), store.snapshot().baseQuoteIds)
        }

    @Test
    fun `not-found disables further syncs`() =
        runTest {
            val store = FakeStore(state(local = listOf("a"), base = listOf("a"), baseVersion = 1L))
            val api = FakeWatchlistApi()
            api.getHandler = { throw Failure.Http(HttpStatusCode.NotFound, "missing") }
            val service = service(api, store)

            service.sync()
            service.sync()

            assertEquals(1, api.getCalls)
        }

    @Test
    fun `unauthorized notifies the auth repository`() =
        runTest {
            val store = FakeStore(state(local = listOf("a"), base = listOf("a"), baseVersion = 1L))
            val api = FakeWatchlistApi()
            api.getHandler = { throw Failure.Http(HttpStatusCode.Unauthorized, "expired") }
            val auth = FakeAuthRepository(AuthState.Authenticated(profile = profile(), sessionEpoch = 1L))
            val service = service(api, store, auth)

            service.sync()

            assertEquals(1, auth.notifySessionExpiredCalls)
        }

    @Test
    fun `logged-out mode does not call the api`() =
        runTest {
            val store = FakeStore(state(local = listOf("a"), base = emptyList(), baseVersion = 0L))
            val api = FakeWatchlistApi()
            val auth = FakeAuthRepository(AuthState.LoggedOut)
            val service = service(api, store, auth)

            service.sync()

            assertEquals(0, api.getCalls)
            assertEquals(0, api.putCalls)
        }

    @Test
    fun `scope mismatch does not call the api`() =
        runTest {
            val store = FakeStore(state(local = listOf("a"), base = emptyList(), baseVersion = 0L))
            val api = FakeWatchlistApi()
            val provider = FakeScopeProvider(FakeScope("other", store))
            val service =
                service(
                    api = api,
                    store = store,
                    provider = provider,
                )

            service.sync()

            assertEquals(0, api.getCalls)
            assertEquals(0, api.putCalls)
        }

    @Test
    fun `account switch during a request discards the response`() =
        runTest {
            val store = FakeStore(state(local = listOf("a"), base = listOf("a"), baseVersion = 1L))
            val api = FakeWatchlistApi()
            val gate = CompletableDeferred<Unit>()
            api.getHandler = {
                gate.await()
                WatchlistResponse(version = 2L, items = listOf(WatchlistItemDto("a")), updatedAt = 2_000L)
            }
            val provider = FakeScopeProvider(FakeScope("user-1", store))
            val service = service(api, store, provider = provider)

            val job = launch { service.sync() }
            runCurrent()
            provider.current.value = FakeScope("user-2", store)
            gate.complete(Unit)
            job.join()

            assertEquals(1L, store.snapshot().baseVersion)
            assertEquals(listOf("a"), store.snapshot().baseQuoteIds)
        }

    private fun TestScope.service(
        api: FakeWatchlistApi,
        store: FakeStore,
        auth: FakeAuthRepository =
            FakeAuthRepository(AuthState.Authenticated(profile = profile(), sessionEpoch = 1L)),
        provider: FakeScopeProvider = FakeScopeProvider(FakeScope("user-1", store)),
    ): WatchlistSyncService =
        WatchlistSyncService(
            watchlistApi = api,
            authRepository = auth,
            scopeProvider = provider,
            scope = backgroundScope,
            now = { 1_000L },
        )

    private fun state(
        local: List<String>,
        base: List<String>,
        baseVersion: Long,
    ) = WatchlistSyncState(
        localQuoteIds = local,
        localFollowedAt = emptyMap(),
        baseQuoteIds = base,
        baseFollowedAt = emptyMap(),
        baseVersion = baseVersion,
        lastSyncedAt = 0L,
    )

    private fun profile() =
        UserProfile(
            id = "user-1",
            username = "alice",
            email = "alice@example.com",
        )

    private class FakeScope(
        override val accountId: String,
        override val watchlistSync: WatchlistSyncStore,
    ) : WatchlistSyncScope

    private class FakeScopeProvider(
        initial: WatchlistSyncScope?,
    ) : WatchlistSyncScopeProvider {
        override val current = MutableStateFlow(initial)
    }

    private class FakeStore(
        initial: WatchlistSyncState,
    ) : WatchlistSyncStore {
        private val stateFlow = MutableStateFlow(initial)
        override val state: Flow<WatchlistSyncState> = stateFlow

        fun snapshot(): WatchlistSyncState = stateFlow.value

        override suspend fun readSyncState(): WatchlistSyncState = stateFlow.value

        override suspend fun applyServerSnapshot(
            serverItems: List<WatchlistEntry>,
            serverVersion: Long,
            syncedAt: Long,
        ) {
            val current = stateFlow.value
            val merged =
                mergeWatchlist(
                    base = current.baseEntries(),
                    local = current.localEntries(),
                    server = serverItems,
                )
            stateFlow.value =
                current.copy(
                    localQuoteIds = merged.map { it.quoteId },
                    localFollowedAt = merged.associate { it.quoteId to it.followedAt },
                    baseQuoteIds = serverItems.map { it.quoteId },
                    baseFollowedAt = serverItems.associate { it.quoteId to it.followedAt },
                    baseVersion = serverVersion,
                    lastSyncedAt = syncedAt,
                )
        }

        override suspend fun setLastSyncedAt(time: Long) {
            stateFlow.value = stateFlow.value.copy(lastSyncedAt = time)
        }

        override suspend fun clearSyncState() {
            stateFlow.value =
                stateFlow.value.copy(
                    baseQuoteIds = emptyList(),
                    baseFollowedAt = emptyMap(),
                    baseVersion = 0L,
                    lastSyncedAt = 0L,
                )
        }

        private fun WatchlistSyncState.localEntries(): List<WatchlistEntry> =
            localQuoteIds.map { WatchlistEntry(it, localFollowedAt[it] ?: 0L) }

        private fun WatchlistSyncState.baseEntries(): List<WatchlistEntry> =
            baseQuoteIds.map { WatchlistEntry(it, baseFollowedAt[it] ?: 0L) }
    }

    private class FakeWatchlistApi : WatchlistApi {
        var getCalls = 0
        var putCalls = 0
        val putRequests = mutableListOf<PutWatchlistRequest>()
        var getHandler: suspend () -> WatchlistResponse = { error("unexpected GET") }
        var putHandler: suspend (PutWatchlistRequest) -> WatchlistResponse = { error("unexpected PUT") }

        override suspend fun getWatchlist(): WatchlistResponse {
            getCalls += 1
            return getHandler()
        }

        override suspend fun putWatchlist(request: PutWatchlistRequest): WatchlistResponse {
            putCalls += 1
            putRequests += request
            return putHandler(request)
        }
    }

    private class FakeAuthRepository(
        initial: AuthState,
    ) : AuthRepository {
        override val authState = MutableStateFlow(initial)
        override val userState = MutableStateFlow(UserState())
        override val userProfile = MutableStateFlow<UserProfile?>(null)
        override val notice = MutableStateFlow<AuthNotice?>(null)
        override val recentAccounts = MutableStateFlow<List<RecentAccount>>(emptyList())
        override var accountDataGeneration: Long = 0L
        override val isSessionRestored = true
        var notifySessionExpiredCalls = 0

        override suspend fun restoreSession() = Unit

        override suspend fun login(
            username: String,
            password: String,
        ): AuthActionResult = AuthActionResult.Success

        override suspend fun register(
            username: String,
            email: String,
            password: String,
        ): AuthActionResult = AuthActionResult.Success

        override suspend fun confirmAccountSwitch(clearLocalData: Boolean): AccountSwitchResult =
            AccountSwitchResult.Confirmed

        override suspend fun cancelAccountSwitch(): AccountSwitchCancelResult =
            AccountSwitchCancelResult(serverRevoked = true)

        override suspend fun logout(clearLocalData: Boolean): LogoutResult =
            LogoutResult(serverRevoked = true, localDataCleared = false)

        override suspend fun refreshProfile() = Unit

        override suspend fun refreshProfileIfStale() = Unit

        override suspend fun updateProfile(nickname: String): Result<Unit> = Result.success(Unit)

        override suspend fun notifySessionExpired(
            failedRefreshToken: String?,
            expectedSessionEpoch: Long?,
        ) {
            notifySessionExpiredCalls += 1
        }

        override suspend fun uploadAvatar(
            imageBytes: ByteArray,
            fileName: String,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun getSessions(): Result<List<UserSession>> = Result.success(emptyList())

        override suspend fun revokeSession(sessionId: String): Result<Unit> = Result.success(Unit)

        override fun consumeNotice(noticeId: Long?) = Unit
    }
}
