package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.account.AccountDataSnapshot
import com.yoke.gainful.model.UserProfile
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryStartupTest {
    @Test
    fun `restore with token and cached profile enters authenticated and refreshes profile`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.seedProfileProto("user-1", "alice")

            env.repository.restoreSession()

            val initial = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-1", initial.profile?.id)
            assertEquals(ProfileSyncState.Refreshing, initial.profileSync)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())

            runCurrent()

            val synced = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals(ProfileSyncState.Synced, synced.profileSync)
            assertEquals("alice@example.com", synced.profile?.email)
            assertEquals("Alice", synced.profile?.nickname)
            assertTrue(env.repository.isSessionRestored)
        }

    @Test
    fun `restore keeps cached profile when background refresh fails transiently`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.seedProfileProto("user-1", "alice")
            env.authenticatedApi.profileFailure = Failure.Transport.Network()

            env.repository.restoreSession()
            runCurrent()

            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-1", state.profile?.id)
            assertIs<ProfileSyncState.Offline>(state.profileSync)
            assertEquals("access-token", env.sessionTokens.access)
            assertEquals("refresh-token", env.sessionTokens.refresh)
        }

    @Test
    fun `restore enters expired when cached profile refresh returns unauthorized`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.seedProfileProto("user-1", "alice")
            env.authenticatedApi.profileFailure = Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized")

            env.repository.restoreSession()
            runCurrent()

            val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
            assertEquals("alice", expired.lastUsername)
            assertEquals(1L, expired.sessionExpiredEventId)
            assertNull(env.sessionTokens.access)
            assertNull(env.sessionTokens.refresh)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals(1, env.syncLifecycle.stopCalls)
        }

    @Test
    fun `restore clears auth when cached profile differs from last user and data exists`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.seedProfileProto("user-1", "alice")
            env.accountStateDataSource.setLastUserId("user-2")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)

            env.repository.restoreSession()
            runCurrent()

            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.sessionTokens.refresh)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-2", env.accountStateDataSource.getLastUserId())
            assertEquals(0, env.cleaner.clearCalls)
            assertEquals(0, env.authenticatedApi.getProfileCalls)
            assertTrue(env.checker.snapshot.hasAccountData)
        }

    @Test
    fun `restore updates last user when cached profile differs but no account data exists`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.seedProfileProto("user-1", "alice")
            env.accountStateDataSource.setLastUserId("user-2")

            env.repository.restoreSession()
            runCurrent()

            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-1", state.profile?.id)
            assertEquals(ProfileSyncState.Synced, state.profileSync)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals(1, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `restore with token only fetches profile and initializes last user`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()

            env.repository.restoreSession()

            val initial = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertNull(initial.profile)
            assertEquals(ProfileSyncState.Refreshing, initial.profileSync)

            runCurrent()

            val synced = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-1", synced.profile?.id)
            assertEquals(ProfileSyncState.Synced, synced.profileSync)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals("user-1", env.userDataSource.getProfile()?.id)
        }

    @Test
    fun `restore with token only and unknown owner does not mix existing account data`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)

            env.repository.restoreSession()
            runCurrent()

            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.sessionTokens.refresh)
            assertEquals(0, env.authenticatedApi.getProfileCalls)
            assertTrue(env.checker.snapshot.hasAccountData)
        }

    @Test
    fun `restore with token only rejects profile that does not match last user when data exists`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(id = "user-2", username = "bob")

            env.repository.restoreSession()
            runCurrent()

            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals(0, env.cleaner.clearCalls)
            assertTrue(env.checker.snapshot.hasAccountData)
        }

    @Test
    fun `restore with token only and transient profile failure stays authenticated without cache`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.authenticatedApi.profileFailure = Failure.Transport.Timeout()

            env.repository.restoreSession()
            runCurrent()

            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertNull(state.profile)
            assertIs<ProfileSyncState.Offline>(state.profileSync)
            assertEquals("access-token", env.sessionTokens.access)
            assertEquals("refresh-token", env.sessionTokens.refresh)
        }

    @Test
    fun `restore with token only and unauthorized profile enters expired`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.authenticatedApi.profileFailure = Failure.Http(HttpStatusCode.Forbidden, "Forbidden")

            env.repository.restoreSession()
            runCurrent()

            val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
            assertNull(expired.lastUsername)
            assertEquals(1L, expired.sessionExpiredEventId)
            assertNull(env.sessionTokens.access)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `restore with profile only initializes last user and clears profile`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedProfileProto("user-1", "alice")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)

            env.repository.restoreSession()

            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertNull(env.userDataSource.getProfile())
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `restore with neither token nor profile is logged out`() =
        runTest {
            val env = createTestEnv(backgroundScope)

            env.repository.restoreSession()

            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.accountStateDataSource.getLastUserId())
            assertTrue(env.repository.isSessionRestored)
        }

    @Test
    fun `cancelled restore leaves session retryable`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.seedProfileProto("user-1", "alice")
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            env.checker.snapshotAction = {
                started.complete(Unit)
                release.await()
                AccountDataSnapshot()
            }

            val job = launch { env.repository.restoreSession() }
            runCurrent()
            assertTrue(started.isCompleted)
            job.cancelAndJoin()

            assertFalse(env.repository.isSessionRestored)

            env.checker.snapshotAction = null
            env.repository.restoreSession()
            runCurrent()

            assertTrue(env.repository.isSessionRestored)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-1", state.profile?.id)
            assertEquals(ProfileSyncState.Synced, state.profileSync)
        }

    @Test
    fun `only authenticated sessions with a profile can start sync`() {
        assertFalse(AuthState.LoggedOut.canStartSync)
        assertFalse(AuthState.Expired().canStartSync)
        assertFalse(AuthState.Authenticated(profile = null).canStartSync)
        assertTrue(
            AuthState.Authenticated(
                profile = UserProfile(id = "user-1", username = "alice", email = "alice@example.com"),
            ).canStartSync,
        )
    }

    @Test
    fun `restore transient storage failure keeps persisted auth for the next launch`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.seedProfileProto("user-1", "alice")
            env.checker.snapshotAction = { error("database busy") }

            env.repository.restoreSession()

            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertTrue(env.repository.isSessionRestored)
            assertEquals("access-token", env.sessionTokens.access)
            assertEquals("refresh-token", env.sessionTokens.refresh)
            assertNotNull(env.userDataSource.getProfile())

            val nextLaunch = createTestEnv(backgroundScope, dataStore = env.dataStore)
            nextLaunch.seedTokens()
            nextLaunch.repository.restoreSession()
            runCurrent()

            val state = assertIs<AuthState.Authenticated>(nextLaunch.repository.authState.value)
            assertEquals("user-1", state.profile?.id)
            assertEquals(ProfileSyncState.Synced, state.profileSync)
        }
}
