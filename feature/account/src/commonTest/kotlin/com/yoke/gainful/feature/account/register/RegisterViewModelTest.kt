package com.yoke.gainful.feature.account.register

import com.yoke.gainful.api.Failure
import com.yoke.gainful.api.RegisterStartResponse
import com.yoke.gainful.data.repository.AuthActionResult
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RegisterViewModelTest {
    @Test
    fun `password shorter than eight characters is rejected`() =
        withViewModel { viewModel, repository ->
            fillValidForm(viewModel, password = "1234567")
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(RegisterError.PasswordTooShort, viewModel.uiState.value.error)
            assertEquals(0, repository.startRegistrationCalls)
        }

    @Test
    fun `password of eight characters starts verification`() =
        withViewModel { viewModel, repository ->
            fillValidForm(viewModel, password = "12345678")
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.error)
            assertEquals(RegisterStep.VERIFY, state.step)
            assertEquals("challenge-1", state.challengeId)
            assertFalse(state.registerSuccess)
        }

    @Test
    fun `password over one hundred twenty eight characters is rejected`() =
        withViewModel { viewModel, repository ->
            fillValidForm(viewModel, password = "a".repeat(129))
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(RegisterError.PasswordTooLong, viewModel.uiState.value.error)
        }

    @Test
    fun `username with invalid characters is rejected`() =
        withViewModel { viewModel, repository ->
            fillValidForm(viewModel, username = "bad name")
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(RegisterError.UsernameInvalid, viewModel.uiState.value.error)
        }

    @Test
    fun `unicode username and allowed characters pass validation`() =
        withViewModel { viewModel, repository ->
            fillValidForm(viewModel, username = "测试_user-1")
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertEquals(RegisterStep.VERIFY, viewModel.uiState.value.step)
        }

    @Test
    fun `password strength length threshold is eight characters`() =
        withViewModel { viewModel, repository ->
            viewModel.onIntent(RegisterIntent.SetPassword("Abcdef1"))
            assertEquals(PasswordStrength.FAIR, viewModel.uiState.value.passwordStrength)

            viewModel.onIntent(RegisterIntent.SetPassword("Abcdefg1"))
            assertEquals(PasswordStrength.MEDIUM, viewModel.uiState.value.passwordStrength)
        }

    @Test
    fun `registration conflict maps to conflict`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    startRegistrationResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.Conflict,
                                message = "Conflict",
                                code = "REGISTRATION_CONFLICT",
                            ),
                        )
                },
        ) { viewModel, repository ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertEquals(RegisterError.Conflict, viewModel.uiState.value.error)
        }

    @Test
    fun `rate limit maps to failed with the server failure`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    startRegistrationResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.TooManyRequests,
                                message = "Too many requests",
                                retryAfter = 30,
                            ),
                        )
                },
        ) { viewModel, repository ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val error = viewModel.uiState.value.error
            assertTrue(error is RegisterError.Failed)
            assertEquals(HttpStatusCode.TooManyRequests, (error.failure as Failure.Http).status)
        }

    @Test
    fun `incomplete otp is rejected locally`() =
        withViewModel { viewModel, repository ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("12345"))
            viewModel.onIntent(RegisterIntent.SubmitOtp)

            assertEquals(RegisterError.OtpIncomplete, viewModel.uiState.value.error)
            assertEquals(0, repository.verifyRegistrationCalls)
        }

    @Test
    fun `invalid otp exposes remaining attempts and clears the code`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    verifyRegistrationResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.BadRequest,
                                message = "Invalid code",
                                code = "VERIFICATION_INVALID",
                                attemptsRemaining = 4,
                            ),
                        )
                },
        ) { viewModel, repository ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            viewModel.onIntent(RegisterIntent.SubmitOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterError.OtpInvalid(4), state.error)
            assertEquals("", state.code)
            assertEquals(1, repository.verifyRegistrationCalls)
        }

    @Test
    fun `expired and locked verification codes map to their states`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    verifyRegistrationResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.BadRequest,
                                message = "Expired",
                                code = "VERIFICATION_EXPIRED",
                            ),
                        )
                },
        ) { viewModel, repository ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            viewModel.onIntent(RegisterIntent.SubmitOtp)
            runCurrent()

            assertEquals(RegisterError.OtpExpired, viewModel.uiState.value.error)
        }

    @Test
    fun `successful otp verification moves to the success step`() =
        withViewModel { viewModel, repository ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            viewModel.onIntent(RegisterIntent.SubmitOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.error)
            assertEquals(RegisterStep.SUCCESS, state.step)
            assertFalse(state.registerSuccess)
        }

    @Test
    fun `entering the app commits the staged registration`() =
        withViewModel { viewModel, repository ->
            reachSuccess(viewModel)
            viewModel.onIntent(RegisterIntent.EnterApp)
            runCurrent()

            assertTrue(viewModel.uiState.value.registerSuccess)
            assertEquals(1, repository.commitRegistrationCalls)
        }

    @Test
    fun `commit account switch prompt can be confirmed`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    commitRegistrationResult =
                        AuthActionResult.AccountSwitchRequired(
                            userId = "user-1",
                            username = "testuser",
                            unownedLocalData = false,
                        )
                },
        ) { viewModel, repository ->
            reachSuccess(viewModel)
            viewModel.onIntent(RegisterIntent.EnterApp)
            runCurrent()

            assertTrue(viewModel.uiState.value.accountSwitch != null)
            assertFalse(viewModel.uiState.value.registerSuccess)

            viewModel.onIntent(RegisterIntent.ConfirmAccountSwitch)
            runCurrent()

            assertNull(viewModel.uiState.value.accountSwitch)
            assertTrue(viewModel.uiState.value.registerSuccess)
            assertEquals(1, repository.confirmAccountSwitchCalls)
        }

    @Test
    fun `cancelling account switch returns to the form`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    commitRegistrationResult =
                        AuthActionResult.AccountSwitchRequired(
                            userId = "user-1",
                            username = "testuser",
                            unownedLocalData = false,
                        )
                },
        ) { viewModel, repository ->
            reachSuccess(viewModel)
            viewModel.onIntent(RegisterIntent.EnterApp)
            runCurrent()
            viewModel.onIntent(RegisterIntent.CancelAccountSwitch)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.accountSwitch)
            assertEquals(RegisterStep.FORM, state.step)
            assertEquals(1, repository.cancelAccountSwitchCalls)
        }

    @Test
    fun `resend updates the challenge and clears the code`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    resendRegistrationResult =
                        Result.success(
                            RegisterStartResponse(
                                challengeId = "challenge-2",
                                maskedEmail = "t••••@test.com",
                                expiresAt = 1_700_000_600_000L,
                                resendAfterSeconds = 60,
                            ),
                        )
                },
        ) { viewModel, repository ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            viewModel.onIntent(RegisterIntent.ResendOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals("challenge-2", state.challengeId)
            assertEquals("", state.code)
            assertEquals(1, repository.resendRegistrationCalls)
        }

    @Test
    fun `back to form cancels the pending registration`() =
        withViewModel { viewModel, repository ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.BackToForm)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.FORM, state.step)
            assertNull(state.challengeId)
            assertEquals(1, repository.cancelPendingRegistrationCalls)
        }

    @Test
    fun `duplicate form submit is ignored after entering verification`() =
        withViewModel { viewModel, repository ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertEquals(1, repository.startRegistrationCalls)
            assertEquals(RegisterStep.VERIFY, viewModel.uiState.value.step)
        }

    private fun TestScope.startVerification(viewModel: RegisterViewModel) {
        fillValidForm(viewModel)
        viewModel.onIntent(RegisterIntent.Submit)
        runCurrent()
    }

    private fun TestScope.reachSuccess(viewModel: RegisterViewModel) {
        startVerification(viewModel)
        viewModel.onIntent(RegisterIntent.SetOtp("123456"))
        viewModel.onIntent(RegisterIntent.SubmitOtp)
        runCurrent()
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
        block: suspend TestScope.(RegisterViewModel, TestAuthRepository) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val viewModel = RegisterViewModel(repository)
            runCurrent()
            block(viewModel, repository)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
