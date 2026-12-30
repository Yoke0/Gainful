package com.yoke.gainful.feature.account.security

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.VerifyCurrentEmailStartResponse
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class VerifyEmailViewModelTest {
    @Test
    fun `start and otp verification move to success`() =
        withViewModel { viewModel, repository ->
            var state = viewModel.uiState.value
            assertEquals("verify-challenge-1", state.challengeId)
            assertEquals("a••••@test.com", state.maskedEmail)
            assertEquals(1, repository.startVerifyCurrentEmailCalls)

            viewModel.onIntent(VerifyEmailIntent.SetOtp("123456"))
            viewModel.onIntent(VerifyEmailIntent.SubmitOtp)
            runCurrent()

            state = viewModel.uiState.value
            assertEquals(VerifyEmailStep.SUCCESS, state.step)
            assertNull(state.error)
            assertEquals(1, repository.verifyCurrentEmailCalls)
        }

    @Test
    fun `resend updates challenge and clears code`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    resendVerifyCurrentEmailResult =
                        Result.success(
                            VerifyCurrentEmailStartResponse(
                                challengeId = "verify-challenge-2",
                                maskedEmail = "a••••@test.com",
                                expiresAt = 1_700_000_600_000L,
                                resendAfterSeconds = 60,
                            ),
                        )
                },
        ) { viewModel, repository ->
            viewModel.onIntent(VerifyEmailIntent.SetOtp("12345"))
            viewModel.onIntent(VerifyEmailIntent.ResendOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals("verify-challenge-2", state.challengeId)
            assertEquals("", state.code)
            assertEquals(1, repository.resendVerifyCurrentEmailCalls)
        }

    @Test
    fun `invalid otp exposes attempts and clears code`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    verifyCurrentEmailResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.BadRequest,
                                message = "Invalid code",
                                code = "VERIFICATION_INVALID",
                                attemptsRemaining = 2,
                            ),
                        )
                },
        ) { viewModel, _ ->
            viewModel.onIntent(VerifyEmailIntent.SetOtp("123456"))
            viewModel.onIntent(VerifyEmailIntent.SubmitOtp)
            runCurrent()

            assertEquals(VerifyEmailError.OtpInvalid(2), viewModel.uiState.value.error)
            assertEquals("", viewModel.uiState.value.code)
        }

    @Test
    fun `otp auto submits once and manual retry works after failure`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    verifyCurrentEmailResult =
                        Result.failure(Failure.Transport.Unknown(RuntimeException("offline")))
                },
        ) { viewModel, repository ->
            viewModel.onIntent(VerifyEmailIntent.SetOtp("123456"))
            runCurrent()

            assertEquals(1, repository.verifyCurrentEmailCalls)
            assertTrue(viewModel.uiState.value.error is VerifyEmailError.Failed)

            viewModel.onIntent(VerifyEmailIntent.SetOtp("123456"))
            runCurrent()
            assertEquals(1, repository.verifyCurrentEmailCalls)

            viewModel.onIntent(VerifyEmailIntent.SubmitOtp)
            runCurrent()
            assertEquals(2, repository.verifyCurrentEmailCalls)
        }

    @Test
    fun `start failure exposes error without a challenge`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    startVerifyCurrentEmailResult =
                        Result.failure(Failure.Transport.Timeout())
                },
        ) { viewModel, _ ->
            val state = viewModel.uiState.value
            assertNull(state.challengeId)
            assertTrue(state.error is VerifyEmailError.Failed)
        }

    private fun withViewModel(
        repository: TestAuthRepository = TestAuthRepository(),
        block: suspend TestScope.(VerifyEmailViewModel, TestAuthRepository) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val viewModel = VerifyEmailViewModel(repository)
            runCurrent()
            block(viewModel, repository)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
