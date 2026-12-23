package com.yoke.gainful.feature.account.profile

import com.yoke.gainful.api.AccountRules
import com.yoke.gainful.api.Failure
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.ProfileSyncState
import com.yoke.gainful.feature.account.TestAuthRepository
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    @Test
    fun `nickname edit prefills display name and cancel discards draft`() {
        val repository = authenticatedRepository()
        withProfileViewModel(repository) { viewModel ->
            viewModel.onIntent(ProfileIntent.StartNicknameEdit)
            var state = viewModel.uiState.value
            assertTrue(state.nicknameEditing)
            assertEquals("Alice", state.nicknameDraft)
            assertNull(state.nicknameError)

            viewModel.onIntent(ProfileIntent.SetNicknameDraft("Bob"))
            assertEquals("Bob", viewModel.uiState.value.nicknameDraft)

            viewModel.onIntent(ProfileIntent.CancelNicknameEdit)
            state = viewModel.uiState.value
            assertFalse(state.nicknameEditing)
            assertEquals("", state.nicknameDraft)
            assertNull(state.nicknameError)
            assertEquals(0, repository.updateProfileCalls)
        }
    }

    @Test
    fun `blank nickname falls back to username for editing`() {
        val repository = authenticatedRepository(profile = testProfile(nickname = null))
        withProfileViewModel(repository) { viewModel ->
            viewModel.onIntent(ProfileIntent.StartNicknameEdit)

            assertTrue(viewModel.uiState.value.nicknameEditing)
            assertEquals("alice", viewModel.uiState.value.nicknameDraft)
        }
    }

    @Test
    fun `nickname validation rejects empty too long and control characters`() {
        withProfileViewModel(authenticatedRepository()) { viewModel ->
            viewModel.onIntent(ProfileIntent.StartNicknameEdit)

            viewModel.onIntent(ProfileIntent.SetNicknameDraft("   "))
            assertEquals(NicknameEditError.Empty, viewModel.uiState.value.nicknameError)

            viewModel.onIntent(ProfileIntent.SetNicknameDraft("a".repeat(AccountRules.NICKNAME_MAX_LENGTH + 1)))
            assertEquals(NicknameEditError.TooLong, viewModel.uiState.value.nicknameError)

            viewModel.onIntent(ProfileIntent.SetNicknameDraft("bad\u0007name"))
            assertEquals(NicknameEditError.Invalid, viewModel.uiState.value.nicknameError)

            viewModel.onIntent(ProfileIntent.SetNicknameDraft("  Bob  "))
            assertNull(viewModel.uiState.value.nicknameError)
        }
    }

    @Test
    fun `saving invalid nickname keeps editor open without calling repository`() {
        val repository = authenticatedRepository()
        withProfileViewModel(repository) { viewModel ->
            viewModel.onIntent(ProfileIntent.StartNicknameEdit)
            viewModel.onIntent(ProfileIntent.SetNicknameDraft("   "))
            viewModel.onIntent(ProfileIntent.SaveNickname)
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.nicknameEditing)
            assertFalse(state.nicknameSaving)
            assertEquals(NicknameEditError.Empty, state.nicknameError)
            assertEquals(0, repository.updateProfileCalls)
        }
    }

    @Test
    fun `failed nickname save can be retried without editing`() {
        assertTrue(
            canSaveNickname(
                saving = false,
                error = NicknameEditError.Failed(Failure.Transport.Network()),
                draft = "Bob",
                currentName = "Alice",
            ),
        )
        assertFalse(
            canSaveNickname(
                saving = false,
                error = NicknameEditError.Empty,
                draft = "Bob",
                currentName = "Alice",
            ),
        )
        assertFalse(
            canSaveNickname(
                saving = true,
                error = null,
                draft = "Bob",
                currentName = "Alice",
            ),
        )
    }

    @Test
    fun `saving unchanged nickname cancels editing without calling repository`() {
        val repository = authenticatedRepository()
        withProfileViewModel(repository) { viewModel ->
            viewModel.onIntent(ProfileIntent.StartNicknameEdit)
            viewModel.onIntent(ProfileIntent.SaveNickname)
            runCurrent()

            val state = viewModel.uiState.value
            assertFalse(state.nicknameEditing)
            assertEquals("", state.nicknameDraft)
            assertNull(state.nicknameError)
            assertEquals(0, repository.updateProfileCalls)
        }
    }

    @Test
    fun `save nickname trims draft and publishes nickname saved event`() {
        val gate = CompletableDeferred<Unit>()
        val repository =
            authenticatedRepository().apply {
                updateProfileGate = gate
            }
        withProfileViewModel(repository) { viewModel ->
            val events = mutableListOf<ProfileEvent>()
            backgroundScope.launch { viewModel.events.collect { events += it } }
            runCurrent()

            viewModel.onIntent(ProfileIntent.StartNicknameEdit)
            viewModel.onIntent(ProfileIntent.SetNicknameDraft("  Bob  "))
            viewModel.onIntent(ProfileIntent.SaveNickname)
            runCurrent()

            var state = viewModel.uiState.value
            assertTrue(state.nicknameEditing)
            assertTrue(state.nicknameSaving)
            assertNull(state.nicknameError)
            assertEquals(1, repository.updateProfileCalls)
            assertEquals("Bob", repository.lastUpdatedNickname)

            viewModel.onIntent(ProfileIntent.StartNicknameEdit)
            viewModel.onIntent(ProfileIntent.CancelNicknameEdit)
            viewModel.onIntent(ProfileIntent.SaveNickname)
            runCurrent()

            state = viewModel.uiState.value
            assertTrue(state.nicknameEditing)
            assertTrue(state.nicknameSaving)
            assertEquals("  Bob  ", state.nicknameDraft)
            assertEquals(1, repository.updateProfileCalls)

            gate.complete(Unit)
            runCurrent()

            state = viewModel.uiState.value
            assertFalse(state.nicknameEditing)
            assertFalse(state.nicknameSaving)
            assertEquals("Bob", state.nicknameDraft)
            assertNull(state.nicknameError)
            assertEquals("Bob", state.profile?.nickname)
            assertEquals(listOf<ProfileEvent>(ProfileEvent.NicknameSaved), events)
        }
    }

    @Test
    fun `save nickname failure keeps editor open and can be retried`() {
        val failure = Failure.Http(HttpStatusCode.InternalServerError, "Server error")
        val repository =
            authenticatedRepository().apply {
                updateProfileResult = Result.failure(failure)
            }
        withProfileViewModel(repository) { viewModel ->
            val events = mutableListOf<ProfileEvent>()
            backgroundScope.launch { viewModel.events.collect { events += it } }
            runCurrent()

            viewModel.onIntent(ProfileIntent.StartNicknameEdit)
            viewModel.onIntent(ProfileIntent.SetNicknameDraft("Bob"))
            viewModel.onIntent(ProfileIntent.SaveNickname)
            runCurrent()

            var state = viewModel.uiState.value
            assertTrue(state.nicknameEditing)
            assertFalse(state.nicknameSaving)
            assertEquals("Bob", state.nicknameDraft)
            assertEquals(NicknameEditError.Failed(failure), state.nicknameError)
            assertEquals("Alice", state.profile?.nickname)
            assertEquals(1, repository.updateProfileCalls)
            assertTrue(events.isEmpty())

            repository.updateProfileResult = Result.success(Unit)
            viewModel.onIntent(ProfileIntent.SaveNickname)
            runCurrent()

            state = viewModel.uiState.value
            assertFalse(state.nicknameEditing)
            assertFalse(state.nicknameSaving)
            assertNull(state.nicknameError)
            assertEquals("Bob", state.nicknameDraft)
            assertEquals("Bob", state.profile?.nickname)
            assertEquals(2, repository.updateProfileCalls)
            assertEquals(listOf<ProfileEvent>(ProfileEvent.NicknameSaved), events)
        }
    }

    @Test
    fun `sessions load exposes loading state and current session data`() {
        val gate = CompletableDeferred<Unit>()
        val repository =
            authenticatedRepository(sessions = listOf(currentSession, otherSession)).apply {
                getSessionsGate = gate
            }
        withProfileViewModel(repository) { viewModel ->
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
            val current = state.sessions.single { it.isCurrent }
            assertEquals("session-current", current.id)
            assertEquals("Android 16", current.deviceInfo)
            assertEquals("192.168.1.10", current.ipAddress)
            assertEquals(1_700_000_000_000L, current.createdAt)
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
        withProfileViewModel(repository) { viewModel ->
            var state = viewModel.uiState.value
            assertFalse(state.sessionsLoading)
            assertEquals(failure, state.sessionsError)
            assertTrue(state.sessionsErrorId > 0L)
            assertTrue(state.sessions.isEmpty())
            assertEquals(1, repository.getSessionsCalls)

            repository.getSessionsFailure = null
            repository.sessions = listOf(currentSession, otherSession)
            viewModel.onIntent(ProfileIntent.RefreshSessions)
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
        withProfileViewModel(repository) { viewModel ->
            val events = mutableListOf<ProfileEvent>()
            backgroundScope.launch { viewModel.events.collect { events += it } }
            runCurrent()

            viewModel.onIntent(ProfileIntent.RevokeSession("session-other"))
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.revokingSessionIds.isEmpty())
            assertNull(state.sessionsError)
            assertEquals(0L, state.sessionsErrorId)
            assertEquals(listOf(currentSession), state.sessions)
            assertEquals(1, repository.revokeSessionCalls)
            assertEquals("session-other", repository.lastRevokedSessionId)
            assertEquals(2, repository.getSessionsCalls)
            assertEquals(listOf<ProfileEvent>(ProfileEvent.SessionRevoked), events)
        }
    }

    @Test
    fun `revoke session failure keeps session and exposes error`() {
        val failure = Failure.Http(HttpStatusCode.InternalServerError, "Server error")
        val repository =
            authenticatedRepository(sessions = listOf(currentSession, otherSession)).apply {
                revokeSessionResult = Result.failure(failure)
            }
        withProfileViewModel(repository) { viewModel ->
            val events = mutableListOf<ProfileEvent>()
            backgroundScope.launch { viewModel.events.collect { events += it } }
            runCurrent()

            viewModel.onIntent(ProfileIntent.RevokeSession("session-other"))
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
        withProfileViewModel(repository) { viewModel ->
            viewModel.onIntent(ProfileIntent.RevokeSession("session-other"))
            runCurrent()

            var state = viewModel.uiState.value
            assertTrue("session-other" in state.revokingSessionIds)
            assertEquals(listOf(currentSession, otherSession), state.sessions)

            viewModel.onIntent(ProfileIntent.RevokeSession("session-other"))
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
    fun `auth profile updates are reflected without retry actions`() {
        val repository = authenticatedRepository(profile = testProfile())
        withProfileViewModel(repository) { viewModel ->
            var state = viewModel.uiState.value
            assertTrue(state.isLoggedIn)
            assertEquals(testProfile(), state.profile)
            assertEquals(1, repository.refreshProfileCalls)

            val updatedProfile = testProfile(nickname = "Alice 2")
            repository.authState.value = AuthState.Authenticated(updatedProfile)
            runCurrent()

            state = viewModel.uiState.value
            assertEquals(updatedProfile, state.profile)
            assertEquals(1, repository.refreshProfileCalls)
        }
    }

    @Test
    fun `logged out and expired states clear profile and session state`() {
        for (nextState in listOf<AuthState>(AuthState.LoggedOut, AuthState.Expired())) {
            val repository = authenticatedRepository(sessions = listOf(currentSession, otherSession))
            withProfileViewModel(repository) { viewModel ->
                viewModel.onIntent(ProfileIntent.StartNicknameEdit)
                viewModel.onIntent(ProfileIntent.SetNicknameDraft("Bob"))
                assertEquals("Bob", viewModel.uiState.value.nicknameDraft)

                repository.authState.value = nextState
                runCurrent()

                assertEquals(ProfileUiState(), viewModel.uiState.value)
                viewModel.onIntent(ProfileIntent.StartNicknameEdit)
                assertFalse(viewModel.uiState.value.nicknameEditing)
            }
        }
    }

    @Test
    fun `logged out state skips profile refresh and session load`() {
        val repository = TestAuthRepository()
        withProfileViewModel(repository) { viewModel ->
            assertEquals(ProfileUiState(), viewModel.uiState.value)
            assertEquals(0, repository.refreshProfileCalls)
            assertEquals(0, repository.getSessionsCalls)
        }
    }

    private fun withProfileViewModel(
        repository: TestAuthRepository = TestAuthRepository(),
        block: suspend TestScope.(ProfileViewModel) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val viewModel = ProfileViewModel(repository)
            runCurrent()
            block(viewModel)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun authenticatedRepository(
        profile: UserProfile = testProfile(),
        profileSync: ProfileSyncState = ProfileSyncState.Synced,
        sessions: List<UserSession> = emptyList(),
    ): TestAuthRepository =
        TestAuthRepository().apply {
            authState.value = AuthState.Authenticated(profile, profileSync)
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
