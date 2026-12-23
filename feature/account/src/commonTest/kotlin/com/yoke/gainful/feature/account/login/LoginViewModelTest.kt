package com.yoke.gainful.feature.account.login

import com.yoke.gainful.api.Failure
import com.yoke.gainful.data.repository.AccountSwitchResult
import com.yoke.gainful.data.repository.AuthActionResult
import com.yoke.gainful.feature.account.TestAuthRepository
import com.yoke.gainful.feature.account.components.AccountSwitchPrompt
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class LoginViewModelTest {
    @Test
    fun `credential failures map to distinct login errors`() =
        runWithMain {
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
                        loginResult = AuthActionResult.Failed(failure)
                    }
                val viewModel = LoginViewModel(repository)

                fillCredentials(viewModel)
                viewModel.onIntent(LoginIntent.Submit)
                runCurrent()

                val state = viewModel.uiState.value
                val expected =
                    if (failure is Failure.Http && failure.status == HttpStatusCode.Unauthorized) {
                        LoginError.InvalidCredentials
                    } else {
                        LoginError.Failed(failure)
                    }
                assertEquals(expected, state.error)
                assertFalse(state.loginSuccess)
                assertNull(state.accountSwitch)
                assertEquals(1, repository.loginCalls)
            }
        }

    @Test
    fun `successful login marks loginSuccess and clears error`() =
        runWithMain {
            val repository = TestAuthRepository()
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.loginSuccess)
            assertNull(state.error)
            assertNull(state.accountSwitch)
            assertFalse(state.isLoading)
            assertEquals(1, repository.loginCalls)
        }

    @Test
    fun `session expired result maps to session expired error`() =
        runWithMain {
            val repository =
                TestAuthRepository().apply {
                    loginResult = AuthActionResult.SessionExpired
                }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(LoginError.SessionExpired, state.error)
            assertFalse(state.loginSuccess)
            assertNull(state.accountSwitch)
        }

    @Test
    fun `blank credentials show empty fields error without calling repository`() =
        runWithMain {
            val repository = TestAuthRepository()
            val viewModel = LoginViewModel(repository)

            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            assertEquals(LoginError.EmptyFields, viewModel.uiState.value.error)
            assertEquals(0, repository.loginCalls)
        }

    @Test
    fun `showSessionExpired sets session expired error`() =
        runWithMain {
            val viewModel = LoginViewModel(TestAuthRepository())

            viewModel.showSessionExpired()

            assertEquals(LoginError.SessionExpired, viewModel.uiState.value.error)
        }

    @Test
    fun `account switch required exposes pending account prompt`() =
        runWithMain {
            val repository =
                TestAuthRepository().apply {
                    loginResult = AuthActionResult.AccountSwitchRequired(userId = "user-2", username = "bob")
                }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(AccountSwitchPrompt(userId = "user-2", username = "bob"), state.accountSwitch)
            assertNull(state.error)
            assertFalse(state.loginSuccess)
            assertFalse(state.accountSwitchInProgress)
            assertNull(state.accountSwitchFailure)
        }

    @Test
    fun `confirm account switch success completes login`() =
        runWithMain {
            val repository =
                TestAuthRepository().apply {
                    loginResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                    confirmAccountSwitchResult = AccountSwitchResult.Confirmed
                }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            viewModel.onIntent(LoginIntent.ConfirmAccountSwitch)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertNull(state.accountSwitchFailure)
            assertFalse(state.accountSwitchInProgress)
            assertTrue(state.loginSuccess)
            assertNull(state.error)
            assertEquals(1, repository.confirmAccountSwitchCalls)
        }

    @Test
    fun `unowned local data prompt can keep data and sign in`() =
        runWithMain {
            val repository =
                TestAuthRepository().apply {
                    loginResult =
                        AuthActionResult.AccountSwitchRequired(
                            userId = "user-2",
                            username = "bob",
                            unownedLocalData = true,
                        )
                    confirmAccountSwitchResult = AccountSwitchResult.Confirmed
                }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            assertTrue(viewModel.uiState.value.accountSwitch?.unownedLocalData == true)
            viewModel.onIntent(LoginIntent.KeepLocalDataAndLogin)
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.loginSuccess)
            assertNull(state.accountSwitch)
            assertEquals(1, repository.confirmAccountSwitchCalls)
            assertEquals(false, repository.lastConfirmAccountSwitchClearLocalData)
        }

    @Test
    fun `confirm account switch failure keeps prompt and shows failure`() =
        runWithMain {
            val failure = Failure.Http(HttpStatusCode.InternalServerError, "Server error")
            val repository =
                TestAuthRepository().apply {
                    loginResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                    confirmAccountSwitchResult = AccountSwitchResult.Failed(failure)
                }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            viewModel.onIntent(LoginIntent.ConfirmAccountSwitch)
            runCurrent()

            val failedState = viewModel.uiState.value
            assertEquals(AccountSwitchPrompt("user-2", "bob"), failedState.accountSwitch)
            assertEquals(failure, failedState.accountSwitchFailure)
            assertFalse(failedState.accountSwitchInProgress)
            assertFalse(failedState.loginSuccess)
            assertNull(failedState.error)

            repository.confirmAccountSwitchResult = AccountSwitchResult.Confirmed
            viewModel.onIntent(LoginIntent.ConfirmAccountSwitch)
            runCurrent()

            val retriedState = viewModel.uiState.value
            assertNull(retriedState.accountSwitch)
            assertNull(retriedState.accountSwitchFailure)
            assertTrue(retriedState.loginSuccess)
            assertEquals(2, repository.confirmAccountSwitchCalls)
        }

    @Test
    fun `confirm account switch session expired clears prompt and reports session expired`() =
        runWithMain {
            val repository =
                TestAuthRepository().apply {
                    loginResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                    confirmAccountSwitchResult = AccountSwitchResult.SessionExpired
                }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            viewModel.onIntent(LoginIntent.ConfirmAccountSwitch)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertNull(state.accountSwitchFailure)
            assertFalse(state.accountSwitchInProgress)
            assertEquals(LoginError.SessionExpired, state.error)
            assertFalse(state.loginSuccess)
        }

    @Test
    fun `cancel account switch clears prompt and stays on login`() =
        runWithMain {
            val failure = Failure.Transport.Network()
            val repository =
                TestAuthRepository().apply {
                    loginResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                    confirmAccountSwitchResult = AccountSwitchResult.Failed(failure)
                }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()
            viewModel.onIntent(LoginIntent.ConfirmAccountSwitch)
            runCurrent()
            assertEquals(failure, viewModel.uiState.value.accountSwitchFailure)

            viewModel.onIntent(LoginIntent.CancelAccountSwitch)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertNull(state.accountSwitchFailure)
            assertFalse(state.accountSwitchInProgress)
            assertFalse(state.loginSuccess)
            assertNull(state.error)
            assertEquals("alice", state.username)
            assertEquals("password1", state.password)
            assertEquals(1, repository.cancelAccountSwitchCalls)
        }

    @Test
    fun `cancel account switch preserves existing error`() =
        runWithMain {
            val repository =
                TestAuthRepository().apply {
                    loginResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()
            viewModel.showSessionExpired()

            viewModel.onIntent(LoginIntent.CancelAccountSwitch)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertEquals(LoginError.SessionExpired, state.error)
            assertFalse(state.loginSuccess)
        }

    @Test
    fun `in-progress confirm ignores duplicate confirm and cancel intents`() =
        runWithMain {
            val gate = CompletableDeferred<Unit>()
            val repository =
                TestAuthRepository().apply {
                    loginResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                    confirmAccountSwitchResult = AccountSwitchResult.Confirmed
                    confirmAccountSwitchGate = gate
                }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            viewModel.onIntent(LoginIntent.ConfirmAccountSwitch)
            assertTrue(viewModel.uiState.value.accountSwitchInProgress)
            viewModel.onIntent(LoginIntent.ConfirmAccountSwitch)
            viewModel.onIntent(LoginIntent.CancelAccountSwitch)
            runCurrent()

            assertEquals(1, repository.confirmAccountSwitchCalls)
            assertEquals(0, repository.cancelAccountSwitchCalls)
            assertEquals(AccountSwitchPrompt("user-2", "bob"), viewModel.uiState.value.accountSwitch)
            assertTrue(viewModel.uiState.value.accountSwitchInProgress)

            gate.complete(Unit)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertFalse(state.accountSwitchInProgress)
            assertTrue(state.loginSuccess)
        }

    @Test
    fun `in-progress cancel ignores duplicate confirm and cancel intents`() =
        runWithMain {
            val gate = CompletableDeferred<Unit>()
            val repository =
                TestAuthRepository().apply {
                    loginResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                    cancelAccountSwitchGate = gate
                }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            viewModel.onIntent(LoginIntent.CancelAccountSwitch)
            assertTrue(viewModel.uiState.value.accountSwitchInProgress)
            viewModel.onIntent(LoginIntent.CancelAccountSwitch)
            viewModel.onIntent(LoginIntent.ConfirmAccountSwitch)
            runCurrent()

            assertEquals(1, repository.cancelAccountSwitchCalls)
            assertEquals(0, repository.confirmAccountSwitchCalls)
            assertEquals(AccountSwitchPrompt("user-2", "bob"), viewModel.uiState.value.accountSwitch)

            gate.complete(Unit)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertFalse(state.accountSwitchInProgress)
            assertFalse(state.loginSuccess)
            assertNull(state.error)
        }

    @Test
    fun `duplicate submit while login is in progress is ignored`() =
        runWithMain {
            val gate = CompletableDeferred<Unit>()
            val repository = TestAuthRepository().apply { loginGate = gate }
            val viewModel = LoginViewModel(repository)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            assertEquals(1, repository.loginCalls)
            assertTrue(viewModel.uiState.value.isLoading)

            gate.complete(Unit)
            runCurrent()

            assertTrue(viewModel.uiState.value.loginSuccess)
            assertFalse(viewModel.uiState.value.isLoading)
        }

    @Test
    fun `session expired prompt is shown once per expiry event`() =
        runWithMain {
            val viewModel = LoginViewModel(TestAuthRepository())

            viewModel.showSessionExpired(1L)
            assertEquals(LoginError.SessionExpired, viewModel.uiState.value.error)
            viewModel.onIntent(LoginIntent.ClearError)
            viewModel.showSessionExpired(1L)
            assertNull(viewModel.uiState.value.error)

            viewModel.showSessionExpired(2L)
            assertEquals(LoginError.SessionExpired, viewModel.uiState.value.error)
        }

    private fun fillCredentials(viewModel: LoginViewModel) {
        viewModel.onIntent(LoginIntent.SetUsername("alice"))
        viewModel.onIntent(LoginIntent.SetPassword("password1"))
    }

    private fun runWithMain(block: suspend TestScope.() -> Unit) =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                block()
            } finally {
                Dispatchers.resetMain()
            }
        }
}
