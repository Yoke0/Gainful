package com.yoke.gainful.feature.account.login

import com.yoke.gainful.api.Failure
import com.yoke.gainful.feature.account.TestAuthRepository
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    @Test
    fun `API failures map to distinct login errors`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                val cases =
                    listOf(
                        Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized"),
                        Failure.Http(HttpStatusCode.Forbidden, "Forbidden"),
                        Failure.Http(HttpStatusCode.Conflict, "Conflict"),
                        Failure.Http(HttpStatusCode.TooManyRequests, "Too many requests", retryAfter = 30),
                        Failure.Http(HttpStatusCode.InternalServerError, "Server error"),
                        Failure.Transport.Timeout(),
                        Failure.Transport.Network(),
                        Failure.Http(HttpStatusCode.PayloadTooLarge, "Too large"),
                        Failure.Http(HttpStatusCode.UnsupportedMediaType, "Unsupported"),
                    )
                for (failure in cases) {
                    val repository =
                        TestAuthRepository().apply {
                            loginResult = Result.failure(failure)
                        }
                    val viewModel = LoginViewModel(repository) {}

                    fillCredentials(viewModel)
                    viewModel.onIntent(LoginIntent.Submit)
                    runCurrent()

                    val expected =
                        if (failure is Failure.Http && failure.status == HttpStatusCode.Unauthorized) {
                            LoginError.InvalidCredentials
                        } else {
                            LoginError.Failed(failure)
                        }
                    assertEquals(expected, viewModel.uiState.value.error)
                    assertFalse(viewModel.uiState.value.loginSuccess)
                }
            } finally {
                Dispatchers.resetMain()
            }
        }

    @Test
    fun `successful login triggers sync once`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            var syncCalls = 0
            val viewModel = LoginViewModel(TestAuthRepository()) { syncCalls++ }
            try {
                fillCredentials(viewModel)
                viewModel.onIntent(LoginIntent.Submit)
                runCurrent()

                assertTrue(viewModel.uiState.value.loginSuccess)
                assertEquals(1, syncCalls)
            } finally {
                Dispatchers.resetMain()
            }
        }

    private fun fillCredentials(viewModel: LoginViewModel) {
        viewModel.onIntent(LoginIntent.SetUsername("alice"))
        viewModel.onIntent(LoginIntent.SetPassword("password1"))
    }
}
