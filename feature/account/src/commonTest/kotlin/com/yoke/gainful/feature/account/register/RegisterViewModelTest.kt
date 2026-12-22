package com.yoke.gainful.feature.account.register

import com.yoke.gainful.api.Failure
import com.yoke.gainful.feature.account.TestAuthRepository
import io.ktor.http.HttpStatusCode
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

    private fun failureRepository(failure: Failure): TestAuthRepository =
        TestAuthRepository().apply {
            registerResult = Result.failure(failure)
        }

    private fun fillValidForm(
        viewModel: RegisterViewModel,
        username: String = "testuser",
        password: String = "12345678",
    ) {
        viewModel.onIntent(RegisterIntent.SetNickname(username))
        viewModel.onIntent(RegisterIntent.SetEmail("test@test.com"))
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
