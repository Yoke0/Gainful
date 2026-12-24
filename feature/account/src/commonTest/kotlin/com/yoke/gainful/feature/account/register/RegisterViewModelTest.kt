package com.yoke.gainful.feature.account.register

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
class RegisterViewModelTest {
    @Test
    fun `password shorter than eight characters is rejected`() =
        withViewModel { viewModel ->
            fillValidForm(viewModel, password = "1234567")
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(RegisterError.PasswordTooShort, viewModel.uiState.value.error)
        }

    @Test
    fun `password of eight characters passes validation`() =
        withViewModel { viewModel ->
            fillValidForm(viewModel, password = "12345678")
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertEquals(null, viewModel.uiState.value.error)
            assertTrue(viewModel.uiState.value.registerSuccess)
        }

    @Test
    fun `password over one hundred twenty eight characters is rejected`() =
        withViewModel { viewModel ->
            fillValidForm(viewModel, password = "a".repeat(129))
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(RegisterError.PasswordTooLong, viewModel.uiState.value.error)
        }

    @Test
    fun `username with invalid characters is rejected`() =
        withViewModel { viewModel ->
            fillValidForm(viewModel, username = "bad name")
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(RegisterError.UsernameInvalid, viewModel.uiState.value.error)
        }

    @Test
    fun `unicode username and allowed characters pass validation`() =
        withViewModel { viewModel ->
            fillValidForm(viewModel, username = "测试_user-1")
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertTrue(viewModel.uiState.value.registerSuccess)
        }

    @Test
    fun `password strength length threshold is eight characters`() =
        withViewModel { viewModel ->
            viewModel.onIntent(RegisterIntent.SetPassword("Abcdef1"))
            assertEquals(PasswordStrength.FAIR, viewModel.uiState.value.passwordStrength)

            viewModel.onIntent(RegisterIntent.SetPassword("Abcdefg1"))
            assertEquals(PasswordStrength.MEDIUM, viewModel.uiState.value.passwordStrength)
        }

    @Test
    fun `conflict maps to CONFLICT instead of empty fields`() =
        withViewModel(repository = failureRepository(Failure.Http(HttpStatusCode.Conflict, "Conflict"))) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertEquals(RegisterError.Conflict, viewModel.uiState.value.error)
        }

    @Test
    fun `rate limit maps to RATE_LIMITED`() =
        withViewModel(
            repository =
                failureRepository(
                    Failure.Http(HttpStatusCode.TooManyRequests, "Too many requests", retryAfter = 30),
                ),
        ) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val error = viewModel.uiState.value.error
            val failed = error as RegisterError.Failed
            assertEquals(HttpStatusCode.TooManyRequests, (failed.failure as Failure.Http).status)
        }

    @Test
    fun `timeout maps to TIMEOUT`() =
        withViewModel(repository = failureRepository(Failure.Transport.Timeout())) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertTrue(viewModel.uiState.value.error is RegisterError.Failed)
        }

    @Test
    fun `session expired result maps to session expired error`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    registerResult = AuthActionResult.SessionExpired
                },
        ) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterError.SessionExpired, state.error)
            assertFalse(state.registerSuccess)
            assertNull(state.accountSwitch)
        }

    @Test
    fun `account switch required exposes pending account prompt`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    registerResult = AuthActionResult.AccountSwitchRequired(userId = "user-2", username = "bob")
                },
        ) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(AccountSwitchPrompt(username = "bob"), state.accountSwitch)
            assertNull(state.error)
            assertFalse(state.registerSuccess)
            assertFalse(state.accountSwitchInProgress)
            assertNull(state.accountSwitchFailure)
        }

    @Test
    fun `confirm account switch success completes registration`() {
        val repository =
            TestAuthRepository().apply {
                registerResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                confirmAccountSwitchResult = AccountSwitchResult.Confirmed
            }
        withViewModel(repository) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            viewModel.onIntent(RegisterIntent.ConfirmAccountSwitch)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertNull(state.accountSwitchFailure)
            assertFalse(state.accountSwitchInProgress)
            assertTrue(state.registerSuccess)
            assertNull(state.error)
            assertEquals(1, repository.confirmAccountSwitchCalls)
        }
    }

    @Test
    fun `unowned local data prompt can keep data and register`() {
        val repository =
            TestAuthRepository().apply {
                registerResult =
                    AuthActionResult.AccountSwitchRequired(
                        userId = "user-2",
                        username = "bob",
                        unownedLocalData = true,
                    )
                confirmAccountSwitchResult = AccountSwitchResult.Confirmed
            }
        withViewModel(repository) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertTrue(viewModel.uiState.value.accountSwitch?.unownedLocalData == true)
            viewModel.onIntent(RegisterIntent.KeepLocalDataAndLogin)
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.registerSuccess)
            assertNull(state.accountSwitch)
            assertEquals(1, repository.confirmAccountSwitchCalls)
            assertEquals(false, repository.lastConfirmAccountSwitchClearLocalData)
        }
    }

    @Test
    fun `confirm account switch failure keeps prompt and shows failure`() {
        val failure = Failure.Http(HttpStatusCode.InternalServerError, "Server error")
        val repository =
            TestAuthRepository().apply {
                registerResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                confirmAccountSwitchResult = AccountSwitchResult.Failed(failure)
            }
        withViewModel(repository) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            viewModel.onIntent(RegisterIntent.ConfirmAccountSwitch)
            runCurrent()

            val failedState = viewModel.uiState.value
            assertEquals(AccountSwitchPrompt("bob"), failedState.accountSwitch)
            assertEquals(failure, failedState.accountSwitchFailure)
            assertFalse(failedState.accountSwitchInProgress)
            assertFalse(failedState.registerSuccess)
            assertNull(failedState.error)

            repository.confirmAccountSwitchResult = AccountSwitchResult.Confirmed
            viewModel.onIntent(RegisterIntent.ConfirmAccountSwitch)
            runCurrent()

            val retriedState = viewModel.uiState.value
            assertNull(retriedState.accountSwitch)
            assertNull(retriedState.accountSwitchFailure)
            assertTrue(retriedState.registerSuccess)
            assertEquals(2, repository.confirmAccountSwitchCalls)
        }
    }

    @Test
    fun `confirm account switch session expired clears prompt and reports session expired`() {
        val repository =
            TestAuthRepository().apply {
                registerResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                confirmAccountSwitchResult = AccountSwitchResult.SessionExpired
            }
        withViewModel(repository) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            viewModel.onIntent(RegisterIntent.ConfirmAccountSwitch)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertNull(state.accountSwitchFailure)
            assertFalse(state.accountSwitchInProgress)
            assertEquals(RegisterError.SessionExpired, state.error)
            assertFalse(state.registerSuccess)
        }
    }

    @Test
    fun `cancel account switch clears prompt and stays on register`() {
        val failure = Failure.Transport.Network()
        val repository =
            TestAuthRepository().apply {
                registerResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                confirmAccountSwitchResult = AccountSwitchResult.Failed(failure)
            }
        withViewModel(repository) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.ConfirmAccountSwitch)
            runCurrent()
            assertEquals(failure, viewModel.uiState.value.accountSwitchFailure)

            viewModel.onIntent(RegisterIntent.CancelAccountSwitch)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertNull(state.accountSwitchFailure)
            assertFalse(state.accountSwitchInProgress)
            assertFalse(state.registerSuccess)
            assertNull(state.error)
            assertEquals("testuser", state.username)
            assertEquals("test@test.com", state.email)
            assertEquals(1, repository.cancelAccountSwitchCalls)
        }
    }

    @Test
    fun `in-progress confirm ignores duplicate confirm and cancel intents`() {
        val gate = CompletableDeferred<Unit>()
        val repository =
            TestAuthRepository().apply {
                registerResult = AuthActionResult.AccountSwitchRequired("user-2", "bob")
                confirmAccountSwitchResult = AccountSwitchResult.Confirmed
                confirmAccountSwitchGate = gate
            }
        withViewModel(repository) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            viewModel.onIntent(RegisterIntent.ConfirmAccountSwitch)
            assertTrue(viewModel.uiState.value.accountSwitchInProgress)
            viewModel.onIntent(RegisterIntent.ConfirmAccountSwitch)
            viewModel.onIntent(RegisterIntent.CancelAccountSwitch)
            runCurrent()

            assertEquals(1, repository.confirmAccountSwitchCalls)
            assertEquals(0, repository.cancelAccountSwitchCalls)
            assertEquals(AccountSwitchPrompt("bob"), viewModel.uiState.value.accountSwitch)
            assertTrue(viewModel.uiState.value.accountSwitchInProgress)

            gate.complete(Unit)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertFalse(state.accountSwitchInProgress)
            assertTrue(state.registerSuccess)
        }
    }

    @Test
    fun `duplicate submit while registration is in progress is ignored`() {
        val gate = CompletableDeferred<Unit>()
        val repository = TestAuthRepository().apply { registerGate = gate }
        withViewModel(repository) { viewModel ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertEquals(1, repository.registerCalls)
            assertTrue(viewModel.uiState.value.isLoading)

            gate.complete(Unit)
            runCurrent()

            assertTrue(viewModel.uiState.value.registerSuccess)
            assertFalse(viewModel.uiState.value.isLoading)
        }
    }

    @Test
    fun `invalid email is rejected`() =
        withViewModel { viewModel ->
            fillValidForm(viewModel, email = "not-an-email")
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(RegisterError.EmailInvalid, viewModel.uiState.value.error)
        }

    @Test
    fun `editing any field clears the current error`() =
        withViewModel { viewModel ->
            fillValidForm(viewModel, email = "not-an-email")
            viewModel.onIntent(RegisterIntent.Submit)
            assertEquals(RegisterError.EmailInvalid, viewModel.uiState.value.error)

            viewModel.onIntent(RegisterIntent.SetEmail("test@test.com"))

            assertNull(viewModel.uiState.value.error)
        }

    @Test
    fun `empty confirm password reports empty fields`() =
        withViewModel { viewModel ->
            viewModel.onIntent(RegisterIntent.SetUsername("testuser"))
            viewModel.onIntent(RegisterIntent.SetEmail("test@test.com"))
            viewModel.onIntent(RegisterIntent.SetPassword("12345678"))
            viewModel.onIntent(RegisterIntent.ToggleAgreement)
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(RegisterError.EmptyFields, viewModel.uiState.value.error)
        }

    @Test
    fun `password length is checked before mismatch`() =
        withViewModel { viewModel ->
            viewModel.onIntent(RegisterIntent.SetUsername("testuser"))
            viewModel.onIntent(RegisterIntent.SetEmail("test@test.com"))
            viewModel.onIntent(RegisterIntent.SetPassword("1234567"))
            viewModel.onIntent(RegisterIntent.SetConfirmPassword("different"))
            viewModel.onIntent(RegisterIntent.ToggleAgreement)
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(RegisterError.PasswordTooShort, viewModel.uiState.value.error)
        }

    private fun failureRepository(failure: Failure): TestAuthRepository =
        TestAuthRepository().apply {
            registerResult = AuthActionResult.Failed(failure)
        }

    private fun fillValidForm(
        viewModel: RegisterViewModel,
        username: String = "testuser",
        email: String = "test@test.com",
        password: String = "12345678",
    ) {
        viewModel.onIntent(RegisterIntent.SetUsername(username))
        viewModel.onIntent(RegisterIntent.SetEmail(email))
        viewModel.onIntent(RegisterIntent.SetPassword(password))
        viewModel.onIntent(RegisterIntent.SetConfirmPassword(password))
        viewModel.onIntent(RegisterIntent.ToggleAgreement)
    }

    private fun withViewModel(
        repository: TestAuthRepository = TestAuthRepository(),
        block: suspend TestScope.(RegisterViewModel) -> Unit,
    ) =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                block(RegisterViewModel(repository))
            } finally {
                Dispatchers.resetMain()
            }
        }
}
