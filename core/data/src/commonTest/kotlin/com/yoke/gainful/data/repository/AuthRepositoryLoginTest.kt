package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.account.AccountDataSnapshot
import com.yoke.gainful.model.UserProfile
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryLoginTest {
    @Test
    fun `login commits tokens and profile then enters authenticated`() =
        runTest {
            val env = createTestEnv(backgroundScope)

            val result = env.repository.login("alice", "password1")

            assertEquals(AuthActionResult.Success, result)
            assertEquals(1, env.sessionTokens.commitCalls)
            assertEquals("access", env.sessionTokens.access)
            assertEquals("refresh", env.sessionTokens.refresh)
            assertTrue(!env.sessionTokens.hasPendingTokens)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals("alice@example.com", env.userDataSource.getProfile()?.email)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-1", state.profile?.id)
            assertEquals(ProfileSyncState.Synced, state.profileSync)
            assertTrue(env.repository.userState.value.isLoggedIn)
            assertEquals("user-1", env.repository.userState.value.userId)
        }

    @Test
    fun `login reports current device`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            val device =
                DeviceInfo(
                    installationId = "3f2a1c9e-7b4d-4a6e-9c2f-1d8e5b7a6c41",
                    platform = "android",
                    model = "Google Pixel 8",
                    osVersion = "15",
                    appVersion = "1.3.5",
                )
            env.deviceInfoProvider.device = device

            env.repository.login("alice", "password1")

            assertEquals(device, env.publicApi.lastLoginRequest?.device)
            assertEquals(1, env.deviceInfoProvider.calls)
        }

    @Test
    fun `login sends an email identifier through the username wire field`() =
        runTest {
            val env = createTestEnv(backgroundScope)

            val result = env.repository.login("alice@example.com", "password1")

            assertEquals(AuthActionResult.Success, result)
            assertEquals("alice@example.com", env.publicApi.lastLoginRequest?.username)
        }

    @Test
    fun `login maps and persists profile createdAt`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(createdAt = 1_700_000_000_000L)

            val result = env.repository.login("alice", "password1")

            assertEquals(AuthActionResult.Success, result)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals(1_700_000_000_000L, state.profile?.createdAt)
            assertEquals(1_700_000_000_000L, env.repository.userProfile.value?.createdAt)
            assertEquals(1_700_000_000_000L, env.userDataSource.getProfile()?.createdAt)
        }

    @Test
    fun `login keeps minimal profile when profile fetch fails transiently`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.authenticatedApi.profileFailure = Failure.Transport.Network()

            val result = env.repository.login("alice", "password1")

            assertEquals(AuthActionResult.Success, result)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals(UserProfile(id = "user-1", username = "alice", email = ""), state.profile)
            assertIs<ProfileSyncState.Offline>(state.profileSync)
            assertEquals("access", env.sessionTokens.access)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals("user-1", env.userDataSource.getProfile()?.id)
        }

    @Test
    fun `login with profile 401 enters expired instead of reporting invalid credentials`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.authenticatedApi.profileFailure = Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized")

            val result = env.repository.login("alice", "password1")

            assertEquals(AuthActionResult.SessionExpired, result)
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
    fun `login credential 401 is returned as a failure and does not stage tokens`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.publicApi.loginFailure = Failure.Http(HttpStatusCode.Unauthorized, "Invalid credentials")

            val result = env.repository.login("alice", "wrong")

            val failed = assertIs<AuthActionResult.Failed>(result)
            assertEquals(HttpStatusCode.Unauthorized, assertIs<Failure.Http>(failed.failure).status)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertEquals(0, env.sessionTokens.commitCalls)
            assertEquals(0, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `register commits session and uses profile response`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(id = "user-2", username = "bob", email = "bob@example.com")

            val result = env.repository.register("bob", "bob@example.com", "password1")

            assertEquals(AuthActionResult.Success, result)
            assertEquals("user-2", env.accountStateDataSource.getLastUserId())
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-2", state.profile?.id)
            assertEquals("bob", state.profile?.username)
            assertEquals(ProfileSyncState.Synced, state.profileSync)
            assertEquals("access", env.sessionTokens.access)
        }

    @Test
    fun `register reports current device`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            val device =
                DeviceInfo(
                    installationId = "3f2a1c9e-7b4d-4a6e-9c2f-1d8e5b7a6c42",
                    platform = "ios",
                    model = "iPhone",
                    osVersion = "18.1",
                    appVersion = "1.3.5",
                )
            env.deviceInfoProvider.device = device

            env.repository.register("bob", "bob@example.com", "password1")

            assertEquals(device, env.publicApi.lastRegisterRequest?.device)
            assertEquals(1, env.deviceInfoProvider.calls)
        }

    @Test
    fun `register profile 403 enters expired`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.authenticatedApi.profileFailure = Failure.Http(HttpStatusCode.Forbidden, "Forbidden")

            val result = env.repository.register("bob", "bob@example.com", "password1")

            assertEquals(AuthActionResult.SessionExpired, result)
            val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
            assertEquals("bob", expired.lastUsername)
            assertNull(env.sessionTokens.access)
        }

    @Test
    fun `register keeps minimal profile when profile fetch fails transiently`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.authenticatedApi.profileFailure = Failure.Transport.Network()

            val result = env.repository.register("bob", "bob@example.com", "password1")

            assertEquals(AuthActionResult.Success, result)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-2", state.profile?.id)
            assertEquals("bob", state.profile?.username)
            assertIs<ProfileSyncState.Offline>(state.profileSync)
            assertEquals("user-2", env.accountStateDataSource.getLastUserId())
            assertEquals("user-2", env.userDataSource.getProfile()?.id)
        }

    @Test
    fun `login rethrows cancellation`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.publicApi.loginFailure = CancellationException("cancelled")

            assertFailsWith<CancellationException> { env.repository.login("alice", "password1") }
        }

    @Test
    fun `same user login restores existing data without account switch`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)

            val result = env.repository.login("alice", "password1")

            assertEquals(AuthActionResult.Success, result)
            assertEquals(0, env.cleaner.clearCalls)
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
        }

    @Test
    fun `different user with local data requires account switch and keeps tokens in memory only`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(id = "user-2", username = "bob", email = "bob@example.com")

            val result = env.repository.login("bob", "password1")

            val required = assertIs<AuthActionResult.AccountSwitchRequired>(result)
            assertEquals("user-2", required.userId)
            assertTrue(env.sessionTokens.hasPendingTokens)
            assertNull(env.sessionTokens.access)
            assertNull(env.sessionTokens.refresh)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertEquals(0, env.authenticatedApi.getProfileCalls)
            assertEquals(0, env.cleaner.clearCalls)
            assertEquals(0, env.sessionTokens.commitCalls)
        }

    @Test
    fun `missing last user with local data exposes unowned data choice`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasWatchlist = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")

            val result = env.repository.login("bob", "password1")

            val required = assertIs<AuthActionResult.AccountSwitchRequired>(result)
            assertTrue(required.unownedLocalData)
            assertTrue(env.sessionTokens.hasPendingTokens)
            assertNull(env.sessionTokens.access)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `unowned local data can be kept and adopted on login`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true, pendingSyncCount = 1)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(id = "user-2", username = "bob", email = "bob@example.com")
            val required = assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))
            assertTrue(required.unownedLocalData)

            val result = env.repository.confirmAccountSwitch(clearLocalData = false)

            assertEquals(AccountSwitchResult.Confirmed, result)
            assertEquals(0, env.cleaner.clearCalls)
            assertEquals(1, env.sessionTokens.commitCalls)
            assertEquals("user-2", env.accountStateDataSource.getLastUserId())
            assertEquals("user-2", env.userDataSource.getProfile()?.id)
            assertTrue(env.checker.snapshot.hasAccountData)
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
        }

    @Test
    fun `unowned local data can still be cleared on login`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(id = "user-2", username = "bob", email = "bob@example.com")
            val required = assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))
            assertTrue(required.unownedLocalData)

            val result = env.repository.confirmAccountSwitch(clearLocalData = true)

            assertEquals(AccountSwitchResult.Confirmed, result)
            assertEquals(1, env.cleaner.clearCalls)
            assertFalse(env.checker.snapshot.hasAccountData)
            assertEquals("user-2", env.accountStateDataSource.getLastUserId())
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
        }

    @Test
    fun `owned local data cannot be kept for a different account`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            val required = assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))
            assertFalse(required.unownedLocalData)

            val result = env.repository.confirmAccountSwitch(clearLocalData = false)

            assertIs<AccountSwitchResult.Failed>(result)
            assertEquals(0, env.cleaner.clearCalls)
            assertTrue(env.sessionTokens.hasPendingTokens)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
        }

    @Test
    fun `different user without local data updates last user and logs in`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(id = "user-2", username = "bob", email = "bob@example.com")

            val result = env.repository.login("bob", "password1")

            assertEquals(AuthActionResult.Success, result)
            assertEquals("user-2", env.accountStateDataSource.getLastUserId())
            assertEquals(0, env.cleaner.clearCalls)
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
        }

    @Test
    fun `confirm account switch clears old data before committing new account`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true, pendingSyncCount = 2)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(id = "user-2", username = "bob", email = "bob@example.com")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))

            val result = env.repository.confirmAccountSwitch()

            assertEquals(AccountSwitchResult.Confirmed, result)
            assertEquals(1, env.cleaner.clearCalls)
            assertEquals(1, env.sessionTokens.commitCalls)
            assertEquals("user-2", env.accountStateDataSource.getLastUserId())
            assertEquals("user-2", env.userDataSource.getProfile()?.id)
            assertEquals("access", env.sessionTokens.access)
            assertTrue(!env.checker.snapshot.hasAccountData)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("bob", state.profile?.username)
            assertEquals(ProfileSyncState.Synced, state.profileSync)
        }

    @Test
    fun `confirm account switch aborts without writing new account when cleanup fails`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            env.cleaner.failure = IllegalStateException("disk full")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))

            val result = env.repository.confirmAccountSwitch()

            assertIs<AccountSwitchResult.Failed>(result)
            assertEquals(0, env.sessionTokens.commitCalls)
            assertTrue(env.sessionTokens.hasPendingTokens)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertTrue(env.checker.snapshot.hasAccountData)
        }

    @Test
    fun `confirm account switch enters expired when profile fetch is unauthorized`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            env.authenticatedApi.profileFailure = Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))

            val result = env.repository.confirmAccountSwitch()

            assertEquals(AccountSwitchResult.SessionExpired, result)
            assertIs<AuthState.Expired>(env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-2", env.accountStateDataSource.getLastUserId())
            assertEquals(1, env.cleaner.clearCalls)
        }

    @Test
    fun `cancel account switch revokes pending session and keeps old data and state`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))

            val result = env.repository.cancelAccountSwitch()

            assertTrue(result.serverRevoked)
            assertEquals(listOf("access"), env.authenticatedApi.revokedAccessTokens)
            assertEquals(0, env.authenticatedApi.logoutCalls)
            assertTrue(!env.sessionTokens.hasPendingTokens)
            assertNull(env.sessionTokens.access)
            assertNull(env.sessionTokens.refresh)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals(0, env.cleaner.clearCalls)
            assertNull(env.repository.notice.value)
        }

    @Test
    fun `cancel account switch keeps expired state and reports server revocation failure`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.seedProfileProto("user-1", "alice")
            env.repository.restoreSession()
            runCurrent()
            env.repository.notifySessionExpired()
            val expiredBefore = assertIs<AuthState.Expired>(env.repository.authState.value)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            env.authenticatedApi.revokeStagedSessionFailure = IllegalStateException("offline")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))

            val result = env.repository.cancelAccountSwitch()

            assertTrue(!result.serverRevoked)
            assertEquals(expiredBefore, env.repository.authState.value)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertTrue(env.checker.snapshot.hasAccountData)
            val notice = env.repository.notice.value
            assertEquals(listOf(AuthNoticeMessage.ACCOUNT_SWITCH_SERVER_SESSION_MAY_REMAIN), notice?.messages)
            env.repository.consumeNotice()
            assertNull(env.repository.notice.value)
        }

    @Test
    fun `killing the app during account switch leaves no persisted new account`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))

            val restarted = createTestEnv(backgroundScope, dataStore = env.dataStore)
            restarted.repository.restoreSession()

            assertEquals(AuthState.LoggedOut, restarted.repository.authState.value)
            assertNull(restarted.userDataSource.getProfile())
            assertEquals("user-1", restarted.accountStateDataSource.getLastUserId())
            assertNull(restarted.sessionTokens.access)
        }

    @Test
    fun `confirm account switch without pending tokens does not clear old data`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))
            env.sessionTokens.discardPendingTokens()

            val result = env.repository.confirmAccountSwitch()

            assertEquals(AccountSwitchResult.SessionExpired, result)
            assertEquals(0, env.cleaner.clearCalls)
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertNull(env.userDataSource.getProfile())
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
        }

    @Test
    fun `confirm account switch profile write failure revokes session and clears pending switch`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))
            env.dataStore.failUpdateWhen = { it.user_profile?.id == "user-2" }

            val result = env.repository.confirmAccountSwitch()

            assertEquals(AccountSwitchResult.SessionExpired, result)
            assertEquals(1, env.cleaner.clearCalls)
            assertEquals(0, env.sessionTokens.commitCalls)
            assertEquals(0, env.authenticatedApi.logoutCalls)
            assertEquals(listOf("access"), env.authenticatedApi.revokedAccessTokens)
            assertNull(env.sessionTokens.access)
            assertNull(env.sessionTokens.refresh)
            assertNull(env.userDataSource.getProfile())
            assertNull(env.accountStateDataSource.getLastUserId())
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            // A retry must not loop on a stale pending prompt.
            val retry = env.repository.confirmAccountSwitch()
            assertIs<AccountSwitchResult.Failed>(retry)
            assertIs<Failure.Transport.Unknown>(retry.failure)
        }

    @Test
    fun `login identity write failure aborts and revokes the pending session`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.dataStore.failUpdateWhen = { it.user_profile?.id == "user-1" }

            val result = env.repository.login("alice", "password1")

            assertIs<AuthActionResult.Failed>(result)
            assertEquals(0, env.sessionTokens.commitCalls)
            assertFalse(env.sessionTokens.hasPendingTokens)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
            assertNull(env.accountStateDataSource.getLastUserId())
            assertEquals(listOf("access"), env.authenticatedApi.revokedAccessTokens)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
        }

    @Test
    fun `login local account check failure aborts and revokes the pending session`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.checker.snapshotAction = { error("disk failure") }

            val result = env.repository.login("alice", "password1")

            assertIs<AuthActionResult.Failed>(result)
            assertEquals(0, env.sessionTokens.commitCalls)
            assertFalse(env.sessionTokens.hasPendingTokens)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
            assertEquals(listOf("access"), env.authenticatedApi.revokedAccessTokens)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
        }

    @Test
    fun `logout while account switch is pending revokes pending session and keeps old data`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))

            val result = env.repository.logout(clearLocalData = false)

            assertTrue(result.serverRevoked)
            assertEquals(listOf("access"), env.authenticatedApi.revokedAccessTokens)
            assertEquals(0, env.authenticatedApi.logoutCalls)
            assertFalse(env.sessionTokens.hasPendingTokens)
            assertNull(env.sessionTokens.access)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertNull(env.repository.notice.value)
        }

    @Test
    fun `logout while account switch is pending reports unrevoked pending session`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            env.authenticatedApi.revokeStagedSessionFailure = IllegalStateException("offline")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))

            val result = env.repository.logout(clearLocalData = false)

            assertFalse(result.serverRevoked)
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertEquals(
                listOf(AuthNoticeMessage.SERVER_SESSION_MAY_REMAIN),
                env.repository.notice.value?.messages,
            )
        }

    @Test
    fun `cancel account switch clears committed tokens from an interrupted confirm`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))
            // Simulate a confirm that committed tokens and was then interrupted before writing the profile.
            env.sessionTokens.commitPendingTokens()

            val result = env.repository.cancelAccountSwitch()

            assertTrue(!result.serverRevoked)
            assertNull(env.sessionTokens.access)
            assertNull(env.sessionTokens.refresh)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertEquals(
                listOf(AuthNoticeMessage.ACCOUNT_SWITCH_SERVER_SESSION_MAY_REMAIN),
                env.repository.notice.value?.messages,
            )
        }

    @Test
    fun `expiry notification while an account switch is pending keeps staged tokens`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.accountStateDataSource.setLastUserId("user-1")
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))

            env.repository.notifySessionExpired(failedRefreshToken = "access")

            assertTrue(env.sessionTokens.hasPendingTokens)
            assertEquals("access", env.sessionTokens.pendingAccessToken)
            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `login while already authenticated is rejected without another request`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            assertEquals(AuthActionResult.Success, env.repository.login("alice", "password1"))
            assertEquals(1, env.publicApi.loginCalls)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)

            val result = env.repository.login("alice", "password1")

            assertIs<AuthActionResult.Failed>(result)
            assertEquals(1, env.publicApi.loginCalls)
            assertEquals(state, env.repository.authState.value)
        }
}
