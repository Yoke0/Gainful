package com.yoke.gainful.feature.account.security

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.feature.account.TestAuthRepository
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AccountSecurityViewModelTest {
    @Test
    fun `sessions load exposes loading state and current session data`() {
        val gate = CompletableDeferred<Unit>()
        val repository =
            authenticatedRepository(sessions = listOf(currentSession, otherSession)).apply {
                getSessionsGate = gate
            }
        withViewModel(repository) { viewModel ->
            var state = viewModel.uiState.value
            assertTrue(state.sessionsLoading)
            assertTrue(state.sessions.isEmpty())
            assertNull(state.sessionsError)
            assertEquals(1, repository.getSessionsCalls)

            gate.complete(Unit)
            runCurrent()

            state = viewModel.uiState.value
            assertFalse(state.sessionsLoading)
            assertNull(state.sessionsError)
            assertEquals(listOf(currentSession, otherSession), state.sessions)
            assertEquals("session-current", state.sessions.single { it.isCurrent }.id)
            assertEquals(1, repository.getSessionsCalls)
        }
    }

    @Test
    fun `sessions load failure exposes error and refresh retries`() {
        val failure = Failure.Transport.Timeout()
        val repository =
            authenticatedRepository().apply {
                getSessionsFailure = failure
            }
        withViewModel(repository) { viewModel ->
            var state = viewModel.uiState.value
            assertFalse(state.sessionsLoading)
            assertEquals(failure, state.sessionsError)
            assertTrue(state.sessionsErrorId > 0L)
            assertEquals(1, repository.getSessionsCalls)

            repository.getSessionsFailure = null
            repository.sessions = listOf(currentSession, otherSession)
            viewModel.onIntent(AccountSecurityIntent.RefreshSessions)
            runCurrent()

            state = viewModel.uiState.value
            assertFalse(state.sessionsLoading)
            assertNull(state.sessionsError)
            assertEquals(0L, state.sessionsErrorId)
            assertEquals(listOf(currentSession, otherSession), state.sessions)
            assertEquals(2, repository.getSessionsCalls)
        }
    }

    @Test
    fun `revoke session success removes it and reloads sessions`() {
        val repository = authenticatedRepository(sessions = listOf(currentSession, otherSession))
        withViewModel(repository) { viewModel ->
            val events = mutableListOf<AccountSecurityEvent>()
            backgroundScope.launch { viewModel.events.collect { events += it } }
            runCurrent()

            viewModel.onIntent(AccountSecurityIntent.RevokeSession("session-other"))
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.revokingSessionIds.isEmpty())
            assertNull(state.sessionsError)
            assertEquals(0L, state.sessionsErrorId)
            assertEquals(listOf(currentSession), state.sessions)
            assertEquals(1, repository.revokeSessionCalls)
            assertEquals("session-other", repository.lastRevokedSessionId)
            assertEquals(2, repository.getSessionsCalls)
            assertEquals(listOf(AccountSecurityEvent.SessionRevoked), events)
        }
    }

    @Test
    fun `revoke session failure keeps session and exposes error`() {
        val failure = Failure.Http(HttpStatusCode.InternalServerError, "Server error")
        val repository =
            authenticatedRepository(sessions = listOf(currentSession, otherSession)).apply {
                revokeSessionResult = Result.failure(failure)
            }
        withViewModel(repository) { viewModel ->
            val events = mutableListOf<AccountSecurityEvent>()
            backgroundScope.launch { viewModel.events.collect { events += it } }
            runCurrent()

            viewModel.onIntent(AccountSecurityIntent.RevokeSession("session-other"))
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.revokingSessionIds.isEmpty())
            assertEquals(failure, state.sessionsError)
            assertTrue(state.sessionsErrorId > 0L)
            assertEquals(listOf(currentSession, otherSession), state.sessions)
            assertEquals(1, repository.revokeSessionCalls)
            assertEquals(1, repository.getSessionsCalls)
            assertTrue(events.isEmpty())
        }
    }

    @Test
    fun `revoke session ignores duplicate while in progress`() {
        val gate = CompletableDeferred<Unit>()
        val repository =
            authenticatedRepository(sessions = listOf(currentSession, otherSession)).apply {
                revokeSessionGate = gate
            }
        withViewModel(repository) { viewModel ->
            viewModel.onIntent(AccountSecurityIntent.RevokeSession("session-other"))
            runCurrent()

            var state = viewModel.uiState.value
            assertTrue("session-other" in state.revokingSessionIds)
            assertEquals(listOf(currentSession, otherSession), state.sessions)

            viewModel.onIntent(AccountSecurityIntent.RevokeSession("session-other"))
            runCurrent()
            assertEquals(1, repository.revokeSessionCalls)
            assertTrue("session-other" in viewModel.uiState.value.revokingSessionIds)

            gate.complete(Unit)
            runCurrent()

            state = viewModel.uiState.value
            assertTrue(state.revokingSessionIds.isEmpty())
            assertEquals(listOf(currentSession), state.sessions)
            assertEquals(1, repository.revokeSessionCalls)
            assertEquals(2, repository.getSessionsCalls)
        }
    }

    @Test
    fun `profile updates are reflected and logged out state clears sessions`() {
        val repository = authenticatedRepository()
        withViewModel(repository) { viewModel ->
            assertEquals(testProfile(), viewModel.uiState.value.profile)

            val updated = testProfile(nickname = "Alice 2")
            repository.authState.value = AuthState.Authenticated(updated)
            runCurrent()
            assertEquals(updated, viewModel.uiState.value.profile)

            repository.authState.value = AuthState.LoggedOut
            runCurrent()
            assertFalse(viewModel.uiState.value.isLoggedIn)
            assertNull(viewModel.uiState.value.profile)
            assertTrue(viewModel.uiState.value.sessions.isEmpty())
        }
    }

    @Test
    fun `refresh reloads profile and sessions`() {
        val repository = authenticatedRepository(sessions = listOf(currentSession))
        withViewModel(repository) { viewModel ->
            val profileCalls = repository.refreshProfileIfStaleCalls
            val sessionCalls = repository.getSessionsCalls
            viewModel.onIntent(AccountSecurityIntent.Refresh)
            runCurrent()
            assertEquals(profileCalls + 1, repository.refreshProfileIfStaleCalls)
            assertEquals(0, repository.refreshProfileCalls)
            assertEquals(sessionCalls + 1, repository.getSessionsCalls)
        }
    }

    private fun withViewModel(
        repository: TestAuthRepository,
        block: suspend TestScope.(AccountSecurityViewModel) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val viewModel = AccountSecurityViewModel(repository)
            viewModel.onIntent(AccountSecurityIntent.Refresh)
            runCurrent()
            block(viewModel)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun authenticatedRepository(
        profile: UserProfile = testProfile(),
        sessions: List<UserSession> = emptyList(),
    ): TestAuthRepository =
        TestAuthRepository().apply {
            authState.value = AuthState.Authenticated(profile)
            this.sessions = sessions
        }

    private fun testProfile(
        username: String = "alice",
        nickname: String? = "Alice",
    ): UserProfile =
        UserProfile(
            id = "user-1",
            username = username,
            email = "alice@example.com",
            nickname = nickname,
            avatarUrl = null,
            createdAt = 1_700_000_000_000L,
        )

    private val currentSession =
        UserSession(
            id = "session-current",
            deviceInfo = "Android 16",
            ipAddress = "192.168.1.10",
            createdAt = 1_700_000_000_000L,
            isCurrent = true,
        )

    private val otherSession =
        UserSession(
            id = "session-other",
            deviceInfo = "Desktop",
            ipAddress = null,
            createdAt = 1_700_000_100_000L,
            isCurrent = false,
        )
}
