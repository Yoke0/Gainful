package com.yoke.gainful.feature.account.profile

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.feature.account.TestAuthRepository
import com.yoke.gainful.model.AvatarHistory
import com.yoke.gainful.model.AvatarHistoryEntry
import com.yoke.gainful.model.UserProfile
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AvatarHistoryViewModelTest {
    @Test
    fun `open loads current avatar and orders history by last used time`() =
        withViewModel { repository, viewModel ->
            repository.avatarHistoryResult =
                Result.success(
                    AvatarHistory(
                        currentAvatarUrl = "/avatars/current.jpg",
                        items =
                            listOf(
                                entry("current", "/avatars/current.jpg", 10L, current = true),
                                entry("older", "/avatars/older.jpg", 5L),
                                entry("newer", "/avatars/newer.jpg", 9L),
                            ),
                    ),
                )

            viewModel.onIntent(AvatarHistoryIntent.Open)
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.isOpen)
            assertFalse(state.isLoading)
            assertNull(state.loadFailure)
            assertEquals("/avatars/current.jpg", state.currentAvatarUrl)
            assertEquals("current", state.currentEntry?.fileId)
            assertEquals(listOf("newer", "older"), state.history.map { it.fileId })
            assertEquals(1, repository.getAvatarHistoryCalls)
        }

    @Test
    fun `load failure exposes retry state and retry reloads`() =
        withViewModel { repository, viewModel ->
            repository.avatarHistoryResult = Result.failure(Failure.Transport.Network())

            viewModel.onIntent(AvatarHistoryIntent.Open)
            runCurrent()
            assertNotNull(viewModel.uiState.value.loadFailure)
            assertFalse(viewModel.uiState.value.isLoading)

            repository.avatarHistoryResult =
                Result.success(AvatarHistory("/avatars/current.jpg", listOf(entry("current", "/avatars/current.jpg", 1L, current = true))))
            viewModel.onIntent(AvatarHistoryIntent.Retry)
            runCurrent()

            assertNull(viewModel.uiState.value.loadFailure)
            assertEquals("current", viewModel.uiState.value.currentEntry?.fileId)
            assertEquals(2, repository.getAvatarHistoryCalls)
        }

    @Test
    fun `legacy current avatar remains visible without a tracked current entry`() =
        withViewModel { repository, viewModel ->
            repository.avatarHistoryResult =
                Result.success(AvatarHistory("/avatars/legacy.jpg", emptyList()))

            viewModel.onIntent(AvatarHistoryIntent.Open)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals("/avatars/legacy.jpg", state.currentAvatarUrl)
            assertNull(state.currentEntry)
            assertTrue(state.history.isEmpty())
        }

    @Test
    fun `restore moves previous current to the first history slot`() =
        withViewModel { repository, viewModel ->
            repository.avatarHistoryResult =
                Result.success(
                    AvatarHistory(
                        currentAvatarUrl = "/avatars/current.jpg",
                        items =
                            listOf(
                                entry("current", "/avatars/current.jpg", 10L, current = true),
                                entry("target", "/avatars/target.jpg", 5L),
                                entry("other", "/avatars/other.jpg", 4L),
                            ),
                    ),
                )
            viewModel.onIntent(AvatarHistoryIntent.Open)
            runCurrent()

            val restored = async { viewModel.events.first() }
            viewModel.onIntent(AvatarHistoryIntent.Restore("target"))
            runCurrent()

            assertEquals(AvatarHistoryEvent.Restored, restored.await())
            val state = viewModel.uiState.value
            assertEquals("target", state.currentEntry?.fileId)
            assertEquals("/avatars/target.jpg", state.currentAvatarUrl)
            assertEquals(listOf("current", "other"), state.history.map { it.fileId })
            assertEquals("target", repository.lastRestoredAvatarFileId)
        }

    @Test
    fun `restore failure emits an error and keeps the list unchanged`() =
        withViewModel { repository, viewModel ->
            repository.avatarHistoryResult =
                Result.success(
                    AvatarHistory(
                        currentAvatarUrl = "/avatars/current.jpg",
                        items =
                            listOf(
                                entry("current", "/avatars/current.jpg", 10L, current = true),
                                entry("target", "/avatars/target.jpg", 5L),
                            ),
                    ),
                )
            viewModel.onIntent(AvatarHistoryIntent.Open)
            runCurrent()
            val failure = Failure.Http(HttpStatusCode.InternalServerError, "boom")
            repository.restoreAvatarResult = Result.failure(failure)

            val failed = async { viewModel.events.first() }
            viewModel.onIntent(AvatarHistoryIntent.Restore("target"))
            runCurrent()

            val event = assertIs<AvatarHistoryEvent.RestoreFailed>(failed.await())
            assertEquals(failure, event.failure)
            val state = viewModel.uiState.value
            assertEquals("current", state.currentEntry?.fileId)
            assertEquals(listOf("target"), state.history.map { it.fileId })
            assertNull(state.restoringFileId)
        }

    @Test
    fun `restore ignores duplicate taps and blocks dismissal until it completes`() =
        withViewModel { repository, viewModel ->
            repository.avatarHistoryResult =
                Result.success(
                    AvatarHistory(
                        currentAvatarUrl = "/avatars/current.jpg",
                        items =
                            listOf(
                                entry("current", "/avatars/current.jpg", 10L, current = true),
                                entry("target", "/avatars/target.jpg", 5L),
                            ),
                    ),
                )
            viewModel.onIntent(AvatarHistoryIntent.Open)
            runCurrent()
            val gate = CompletableDeferred<Unit>()
            repository.restoreAvatarGate = gate

            viewModel.onIntent(AvatarHistoryIntent.Restore("target"))
            runCurrent()
            viewModel.onIntent(AvatarHistoryIntent.Restore("target"))
            viewModel.onIntent(AvatarHistoryIntent.Dismiss)
            runCurrent()

            assertEquals(1, repository.restoreAvatarCalls)
            assertTrue(viewModel.uiState.value.isOpen)
            assertEquals("target", viewModel.uiState.value.restoringFileId)

            gate.complete(Unit)
            runCurrent()

            assertEquals("target", viewModel.uiState.value.currentEntry?.fileId)
            assertNull(viewModel.uiState.value.restoringFileId)
        }

    @Test
    fun `logout closes and clears the history sheet`() =
        withViewModel { repository, viewModel ->
            repository.avatarHistoryResult =
                Result.success(AvatarHistory("/avatars/current.jpg", listOf(entry("current", "/avatars/current.jpg", 1L, current = true))))
            viewModel.onIntent(AvatarHistoryIntent.Open)
            runCurrent()
            assertTrue(viewModel.uiState.value.isOpen)

            repository.authState.value = AuthState.LoggedOut
            runCurrent()

            assertEquals(AvatarHistoryUiState(), viewModel.uiState.value)
        }

    @Test
    fun `external profile avatar change reloads an open history sheet`() =
        withViewModel { repository, viewModel ->
            repository.avatarHistoryResult =
                Result.success(
                    AvatarHistory(
                        currentAvatarUrl = "/avatars/current.jpg",
                        items = listOf(entry("current", "/avatars/current.jpg", 1L, current = true)),
                    ),
                )
            viewModel.onIntent(AvatarHistoryIntent.Open)
            runCurrent()
            assertEquals(1, repository.getAvatarHistoryCalls)

            repository.avatarHistoryResult =
                Result.success(
                    AvatarHistory(
                        currentAvatarUrl = "/avatars/external.jpg",
                        items = listOf(entry("external", "/avatars/external.jpg", 2L, current = true)),
                    ),
                )
            val authenticated = assertIs<AuthState.Authenticated>(repository.authState.value)
            repository.authState.value =
                authenticated.copy(profile = authenticated.profile?.copy(avatarUrl = "/avatars/external.jpg"))
            runCurrent()

            assertEquals(2, repository.getAvatarHistoryCalls)
            assertEquals("/avatars/external.jpg", viewModel.uiState.value.currentAvatarUrl)
            assertEquals("external", viewModel.uiState.value.currentEntry?.fileId)
        }

    private fun entry(
        fileId: String,
        avatarUrl: String,
        lastUsedAt: Long,
        current: Boolean = false,
    ) = AvatarHistoryEntry(
        fileId = fileId,
        avatarUrl = avatarUrl,
        lastUsedAt = lastUsedAt,
        isCurrent = current,
    )

    private fun withViewModel(
        block: suspend TestScope.(TestAuthRepository, AvatarHistoryViewModel) -> Unit,
    ) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository =
                TestAuthRepository().apply {
                    authState.value =
                        AuthState.Authenticated(
                            UserProfile(
                                id = "user-1",
                                username = "alice",
                                email = "alice@example.com",
                            ),
                        )
                }
            val viewModel = AvatarHistoryViewModel(authRepository = repository, nowMillis = { 100L })
            block(repository, viewModel)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
