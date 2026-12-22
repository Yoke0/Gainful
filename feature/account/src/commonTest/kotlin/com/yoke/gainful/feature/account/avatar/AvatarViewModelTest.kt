package com.yoke.gainful.feature.account.avatar

import com.yoke.gainful.api.Failure
import com.yoke.gainful.feature.account.TestAuthRepository
import com.yoke.gainful.model.UserProfile
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AvatarViewModelTest {
    @Test
    fun `upload API failures map to distinct avatar errors`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                val cases =
                    listOf(
                        Failure.Http(HttpStatusCode.PayloadTooLarge, "Too large") to AvatarError.TooLarge,
                        Failure.Http(HttpStatusCode.UnsupportedMediaType, "Unsupported") to AvatarError.UnsupportedType,
                        Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized") to null,
                        Failure.Http(HttpStatusCode.Forbidden, "Forbidden") to null,
                        Failure.Http(HttpStatusCode.TooManyRequests, "Too many requests", retryAfter = 30) to null,
                        Failure.Http(HttpStatusCode.InternalServerError, "Server error") to null,
                        Failure.Transport.Timeout() to null,
                        Failure.Transport.Network() to null,
                    )
                for ((failure, expected) in cases) {
                    val repository =
                        TestAuthRepository().apply {
                            uploadResult = Result.failure(failure)
                        }
                    val viewModel = AvatarViewModel(repository) { bytes, _ -> bytes }
                    viewModel.onIntent(AvatarIntent.SelectImage(byteArrayOf(1, 2, 3), "avatar.png"))
                    runCurrent()
                    viewModel.onIntent(AvatarIntent.Confirm)
                    runCurrent()

                    assertEquals(expected ?: AvatarError.Failed(failure), viewModel.uiState.value.error)
                }
            } finally {
                Dispatchers.resetMain()
            }
        }

    @Test
    fun `successful upload stores the returned avatar url`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                val repository =
                    TestAuthRepository().apply {
                        userProfile.value =
                            UserProfile(
                                id = "user-1",
                                username = "alice",
                                email = "",
                                avatarUrl = "/avatars/new.png",
                            )
                    }
                val viewModel = AvatarViewModel(repository) { bytes, _ -> bytes }
                viewModel.onIntent(AvatarIntent.SelectImage(byteArrayOf(1, 2, 3), "avatar.png"))
                runCurrent()
                viewModel.onIntent(AvatarIntent.Confirm)
                runCurrent()

                assertTrue(viewModel.uiState.value.saveSuccess)
                assertEquals("/avatars/new.png", viewModel.uiState.value.avatarUrl)
            } finally {
                Dispatchers.resetMain()
            }
        }
}
