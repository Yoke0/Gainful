package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.AuthResponse
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.account.AccountDataSnapshot
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.proto.AppSettingsProto
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositorySessionTest {
    @Test
    fun `session expiry clears auth state and stops sync and preserves account data`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true, pendingSyncCount = 2)

            env.repository.notifySessionExpired()

            val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
            assertEquals("alice", expired.lastUsername)
            assertEquals(1L, expired.sessionExpiredEventId)
            assertNull(env.sessionTokens.access)
            assertNull(env.sessionTokens.refresh)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals(1, env.syncLifecycle.stopCalls)
            assertEquals(0, env.cleaner.clearCalls)
            assertTrue(env.authenticatedApi.clearCachedCalls >= 1)
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals(2, env.checker.snapshot.pendingSyncCount)
        }

    @Test
    fun `repeated expiry while expired does not re-trigger but re-login then expiry increments event id`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)

            env.repository.notifySessionExpired()
            env.repository.notifySessionExpired()
            assertEquals(1L, assertIs<AuthState.Expired>(env.repository.authState.value).sessionExpiredEventId)

            val loginResult = env.repository.login("alice", "password1")
            assertEquals(AuthActionResult.Success, loginResult)
            assertIs<AuthState.Authenticated>(env.repository.authState.value)

            env.repository.notifySessionExpired()
            val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
            assertEquals(2L, expired.sessionExpiredEventId)
            assertEquals("alice", expired.lastUsername)
        }

    @Test
    fun `refresh profile 401 and 403 enter expired and keep data`() =
        runTest {
            for (status in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden)) {
                val env = loggedInEnv(backgroundScope)
                env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
                env.authenticatedApi.profileFailure = Failure.Http(status, "denied")

                env.repository.refreshProfile()

                val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
                assertEquals("alice", expired.lastUsername)
                assertEquals(1L, expired.sessionExpiredEventId)
                assertNull(env.sessionTokens.access)
                assertNull(env.userDataSource.getProfile())
                assertEquals("user-1", env.accountStateDataSource.getLastUserId())
                assertTrue(env.checker.snapshot.hasAccountData)
                assertEquals(0, env.cleaner.clearCalls)
            }
        }

    @Test
    fun `refresh profile expired refresh token enters expired`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.profileFailure = RefreshTokenExpiredException()

            env.repository.refreshProfile()

            val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
            assertEquals(1L, expired.sessionExpiredEventId)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
        }

    @Test
    fun `refresh profile transient failure keeps session offline and can recover on retry`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.authenticatedApi.profileFailure = Failure.Transport.Network()

            env.repository.refreshProfile()

            val offline = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-1", offline.profile?.id)
            assertIs<ProfileSyncState.Offline>(offline.profileSync)
            assertEquals("access", env.sessionTokens.access)
            assertEquals("user-1", env.userDataSource.getProfile()?.id)
            assertEquals(0, env.cleaner.clearCalls)

            env.authenticatedApi.profileFailure = null
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(nickname = "Alice Updated")
            env.repository.refreshProfile()

            val synced = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals(ProfileSyncState.Synced, synced.profileSync)
            assertEquals("Alice Updated", synced.profile?.nickname)
            assertEquals("Alice Updated", env.userDataSource.getProfile()?.nickname)
        }

    @Test
    fun `refresh profile server error keeps cached profile and exposes retryable error`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.profileFailure =
                Failure.Http(HttpStatusCode.InternalServerError, "Internal server error")

            env.repository.refreshProfile()

            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertIs<ProfileSyncState.Error>(state.profileSync)
            assertEquals("user-1", state.profile?.id)
            assertEquals("access", env.sessionTokens.access)
            assertEquals(0, env.syncLifecycle.stopCalls)
        }

    @Test
    fun `upload avatar unauthorized enters expired`() =
        runTest {
            for (failure in listOf(
                Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized"),
                Failure.Http(HttpStatusCode.Forbidden, "Forbidden"),
                RefreshTokenExpiredException(),
            )) {
                val env = loggedInEnv(backgroundScope)
                env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
                env.authenticatedApi.avatarFailure = failure

                val result = env.repository.uploadAvatar(byteArrayOf(1), "avatar.png")

                assertTrue(result.isFailure)
                val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
                assertEquals(1L, expired.sessionExpiredEventId)
                assertNull(env.sessionTokens.access)
                assertNull(env.userDataSource.getProfile())
                assertTrue(env.checker.snapshot.hasAccountData)
                assertEquals(0, env.cleaner.clearCalls)
            }
        }

    @Test
    fun `network expiry notifier enters expired`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)

            env.notifier.notifyExpired()

            val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
            assertEquals("alice", expired.lastUsername)
            assertEquals(1L, expired.sessionExpiredEventId)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
            assertTrue(env.checker.snapshot.hasAccountData)
        }

    @Test
    fun `logout default keeps account data and last user`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true, pendingSyncCount = 1)

            val result = env.repository.logout(clearLocalData = false)

            assertEquals(LogoutResult(serverRevoked = true, localDataCleared = true), result)
            assertEquals(1, env.authenticatedApi.logoutCalls)
            assertEquals(1, env.syncLifecycle.stopCalls)
            assertEquals(0, env.cleaner.clearCalls)
            assertNull(env.sessionTokens.access)
            assertNull(env.sessionTokens.refresh)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertTrue(env.checker.snapshot.hasAccountData)
            assertNull(env.repository.notice.value)
        }

    @Test
    fun `logout default initializes last user from cached profile on upgrade`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedProfileProto("user-1", "alice")

            val result = env.repository.logout(clearLocalData = false)

            assertTrue(result.serverRevoked)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertNull(env.userDataSource.getProfile())
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
        }

    @Test
    fun `logout clear account data clears account scope but keeps device settings`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true, pendingSyncCount = 3)
            env.dataStore.updateData { data ->
                data.copy(app_settings = (data.app_settings ?: AppSettingsProto()).copy(refresh_minutes = 7))
            }

            val result = env.repository.logout(clearLocalData = true)

            assertEquals(LogoutResult(serverRevoked = true, localDataCleared = true), result)
            assertEquals(1, env.cleaner.clearCalls)
            assertNull(env.accountStateDataSource.getLastUserId())
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertTrue(!env.checker.snapshot.hasAccountData)
            assertEquals(7, env.dataStore.current.app_settings?.refresh_minutes)
        }

    @Test
    fun `logout server revocation failure still completes locally and surfaces notice`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.authenticatedApi.logoutFailure = IllegalStateException("offline")

            val result = env.repository.logout(clearLocalData = false)

            assertEquals(LogoutResult(serverRevoked = false, localDataCleared = true), result)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
            assertTrue(env.checker.snapshot.hasAccountData)
            val notice = env.repository.notice.value
            assertEquals(listOf(AuthNoticeMessage.SERVER_SESSION_MAY_REMAIN), notice?.messages)
            env.repository.consumeNotice()
            assertNull(env.repository.notice.value)
        }

    @Test
    fun `logout cleanup failure still clears auth and surfaces notice`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.cleaner.failure = IllegalStateException("disk full")

            val result = env.repository.logout(clearLocalData = true)

            assertEquals(LogoutResult(serverRevoked = true, localDataCleared = false), result)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
            val notice = env.repository.notice.value
            assertEquals(listOf(AuthNoticeMessage.ACCOUNT_DATA_CLEAR_FAILED), notice?.messages)
        }

    @Test
    fun `expiry initializes last user from cached profile before clearing it`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.seedProfileProto("user-1", "alice")

            env.repository.notifySessionExpired()

            val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
            assertEquals("alice", expired.lastUsername)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertNull(env.userDataSource.getProfile())
        }

    @Test
    fun `stale expiry notifications do not expire the current session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            val current = assertIs<AuthState.Authenticated>(env.repository.authState.value)

            env.repository.notifySessionExpired(
                failedRefreshToken = "stale-refresh",
                expectedSessionEpoch = current.sessionEpoch,
            )
            env.repository.notifySessionExpired(
                failedRefreshToken = "refresh",
                expectedSessionEpoch = current.sessionEpoch - 1,
            )

            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals(current.sessionEpoch, state.sessionEpoch)
            assertEquals("access", env.sessionTokens.access)
            assertEquals("refresh", env.sessionTokens.refresh)
            assertEquals(0, env.cleaner.clearCalls)
            assertEquals(0, env.syncLifecycle.stopCalls)
        }

    @Test
    fun `stale avatar refresh failure does not expire the current session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.avatarFailure = RefreshTokenExpiredException("stale-refresh")

            val result = env.repository.uploadAvatar(byteArrayOf(1), "avatar.png")

            assertTrue(result.isFailure)
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("access", env.sessionTokens.access)
            assertEquals("refresh", env.sessionTokens.refresh)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `logout cancellation still completes local cleanup`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            env.authenticatedApi.logoutResponder = {
                started.complete(Unit)
                release.await()
            }

            val job = launch { env.repository.logout(clearLocalData = true) }
            runCurrent()
            assertTrue(started.isCompleted)

            job.cancel()
            release.complete(Unit)
            job.join()

            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.sessionTokens.refresh)
            assertNull(env.userDataSource.getProfile())
            assertNull(env.repository.userProfile.value)
            assertFalse(env.repository.userState.value.isLoggedIn)
            assertNull(env.accountStateDataSource.getLastUserId())
            assertEquals(1, env.cleaner.clearCalls)
            assertEquals(1, env.syncLifecycle.stopAndAwaitCalls)
        }

    @Test
    fun `logout treats a rejected refresh as an already invalid server session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.logoutFailure = RefreshTokenExpiredException("refresh")

            val result = env.repository.logout(clearLocalData = false)

            assertEquals(LogoutResult(serverRevoked = true, localDataCleared = true), result)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.repository.notice.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
        }

    @Test
    fun `logout suppresses expiry events triggered while revoking the session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.logoutResponder = {
                env.notifier.notifyExpired("refresh")
                throw Failure.Http(HttpStatusCode.InternalServerError, "server error")
            }

            val result = env.repository.logout(clearLocalData = false)

            assertFalse(result.serverRevoked)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertEquals(listOf(AuthNoticeMessage.SERVER_SESSION_MAY_REMAIN), env.repository.notice.value?.messages)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
        }

    @Test
    fun `cancelling refreshProfile does not leave the profile stuck refreshing`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            env.authenticatedApi.profileResponder = {
                started.complete(Unit)
                release.await()
                env.authenticatedApi.profileResponse.copy(nickname = "Alice Refreshed")
            }

            val job = launch { env.repository.refreshProfile() }
            runCurrent()
            assertTrue(started.isCompleted)
            job.cancelAndJoin()

            release.complete(Unit)
            runCurrent()

            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals(ProfileSyncState.Synced, state.profileSync)
            assertEquals("Alice Refreshed", state.profile?.nickname)
        }

    @Test
    fun `stale profile refresh after logout does not resurrect profile state`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            env.authenticatedApi.profileResponder = {
                started.complete(Unit)
                release.await()
                env.authenticatedApi.profileResponse.copy(nickname = "Stale Alice")
            }
            env.checker.snapshotAction = {
                AccountDataSnapshot(hasTransactions = true)
            }

            val refreshJob = launch { env.repository.refreshProfile() }
            runCurrent()
            assertTrue(started.isCompleted)

            env.repository.logout(clearLocalData = true)
            release.complete(Unit)
            refreshJob.join()
            runCurrent()

            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.userDataSource.getProfile())
            assertNull(env.accountStateDataSource.getLastUserId())
            assertNull(env.repository.userProfile.value)
        }

    @Test
    fun `expiry completes even when stopping sync cancels the caller`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            val job = launch { env.repository.notifySessionExpired() }
            env.syncLifecycle.onStop = { job.cancel() }

            runCurrent()
            job.join()

            val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
            assertEquals(1L, expired.sessionExpiredEventId)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
        }

    @Test
    fun `successful avatar upload updates state and persisted profile`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.avatarUrl = "/avatars/new.png"

            val result = env.repository.uploadAvatar(byteArrayOf(1), "avatar.png")

            assertTrue(result.isSuccess)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("/avatars/new.png", state.profile?.avatarUrl)
            assertEquals("/avatars/new.png", env.userDataSource.getProfile()?.avatarUrl)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `non-auth avatar failure does not expire the session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.avatarFailure =
                Failure.Http(HttpStatusCode.PayloadTooLarge, "Avatar too large")

            val result = env.repository.uploadAvatar(byteArrayOf(1), "avatar.png")

            assertTrue(result.isFailure)
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("access", env.sessionTokens.access)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `avatar cancellation is rethrown without expiring`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.avatarFailure = CancellationException("cancelled")

            assertFailsWith<CancellationException> {
                env.repository.uploadAvatar(byteArrayOf(1), "avatar.png")
            }

            assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("access", env.sessionTokens.access)
        }

    @Test
    fun `avatar generic failure maps to unknown without expiring`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.avatarFailure = IllegalStateException("boom")

            val result = env.repository.uploadAvatar(byteArrayOf(1), "avatar.png")

            assertTrue(result.isFailure)
            assertIs<Failure.Transport.Unknown>(result.exceptionOrNull())
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `profile refresh completing during logout cleanup does not resurrect profile or last user`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            env.authenticatedApi.profileResponder = {
                started.complete(Unit)
                release.await()
                env.authenticatedApi.profileResponse.copy(nickname = "Stale Alice")
            }

            val refreshJob = launch { env.repository.refreshProfile() }
            runCurrent()
            assertTrue(started.isCompleted)
            env.cleaner.afterClear = {
                release.complete(Unit)
                refreshJob.join()
            }

            val result = env.repository.logout(clearLocalData = true)

            assertTrue(result.localDataCleared)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.userDataSource.getProfile())
            assertNull(env.accountStateDataSource.getLastUserId())
            assertNull(env.repository.userProfile.value)
        }

    @Test
    fun `avatar writes during logout cleanup do not survive clear logout`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.cleaner.afterClear = {
                env.repository.uploadAvatar(byteArrayOf(1), "avatar.png")
            }

            val result = env.repository.logout(clearLocalData = true)

            assertTrue(result.localDataCleared)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.userDataSource.getProfile())
            assertNull(env.accountStateDataSource.getLastUserId())
        }

    @Test
    fun `pushed session revocation expires only the matching session`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            val sessionId = "session-1"
            val payload = Base64.UrlSafe.encode("""{"sid":"$sessionId"}""".encodeToByteArray())
            env.publicApi.loginResponse = AuthResponse("header.$payload.sig", "refresh", "user-1", "alice")
            assertEquals(AuthActionResult.Success, env.repository.login("alice", "password1"))
            assertEquals(sessionId, env.repository.currentSessionId())

            env.repository.notifySessionRevoked("other-session")
            assertIs<AuthState.Authenticated>(env.repository.authState.value)

            env.repository.notifySessionRevoked(sessionId)
            assertIs<AuthState.Expired>(env.repository.authState.value)
        }

    private suspend fun loggedInEnv(
        backgroundScope: CoroutineScope,
    ): TestEnv {
        val env = createTestEnv(backgroundScope)
        val result = env.repository.login("alice", "password1")
        assertEquals(AuthActionResult.Success, result)
        assertIs<AuthState.Authenticated>(env.repository.authState.value)
        return env
    }
}
