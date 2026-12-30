package com.yoke.gainful.feature.account.security

import com.yoke.gainful.api.rest.EmailChangeStartResponse
import com.yoke.gainful.api.rest.EmailChangeStep
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.feature.account.TestAuthRepository
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
import com.yoke.gainful.model.UserProfile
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
class ChangeEmailViewModelTest {
    @Test
    fun `verified account goes through old and new otp`() =
        withViewModel { viewModel, repository ->
            fillForm(viewModel)
            viewModel.onIntent(ChangeEmailIntent.SubmitForm)
            runCurrent()

            var state = viewModel.uiState.value
            assertEquals(ChangeEmailStep.OTP_OLD, state.step)
            assertEquals("email-challenge-1", state.challengeId)

            viewModel.onIntent(ChangeEmailIntent.SetOtp("123456"))
            viewModel.onIntent(ChangeEmailIntent.SubmitOtpOld)
            runCurrent()

            state = viewModel.uiState.value
            assertEquals(ChangeEmailStep.OTP_NEW, state.step)
            assertEquals("email-challenge-2", state.challengeId)
            assertEquals("n••••@test.com", state.maskedEmail)

            viewModel.onIntent(ChangeEmailIntent.SetOtp("123456"))
            viewModel.onIntent(ChangeEmailIntent.SubmitOtpNew)
            runCurrent()

            state = viewModel.uiState.value
            assertEquals(ChangeEmailStep.SUCCESS, state.step)
            assertEquals(1, repository.startEmailChangeCalls)
            assertEquals(1, repository.verifyEmailChangeOldCalls)
            assertEquals(1, repository.verifyEmailChangeNewCalls)
        }

    @Test
    fun `legacy account skips old email otp`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    startEmailChangeResult =
                        Result.success(
                            EmailChangeStartResponse(
                                challengeId = "email-challenge-new",
                                maskedEmail = "n••••@test.com",
                                expiresAt = 1_700_000_600_000L,
                                resendAfterSeconds = 0,
                                nextStep = EmailChangeStep.VERIFY_NEW_EMAIL,
                            ),
                        )
                },
        ) { viewModel, _ ->
            fillForm(viewModel)
            viewModel.onIntent(ChangeEmailIntent.SubmitForm)
            runCurrent()

            assertEquals(ChangeEmailStep.OTP_NEW, viewModel.uiState.value.step)
        }

    @Test
    fun `email unavailable is shown after new email verification`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    verifyEmailChangeNewResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.Conflict,
                                message = "Email unavailable",
                                code = "EMAIL_UNAVAILABLE",
                            ),
                        )
                },
        ) { viewModel, _ ->
            reachNewOtp(viewModel)
            viewModel.onIntent(ChangeEmailIntent.SetOtp("123456"))
            viewModel.onIntent(ChangeEmailIntent.SubmitOtpNew)
            runCurrent()

            assertEquals(ChangeEmailError.EmailUnavailable, viewModel.uiState.value.error)
        }

    @Test
    fun `current password invalid maps to form error`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    startEmailChangeResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.BadRequest,
                                message = "Current password is incorrect",
                                code = "CURRENT_PASSWORD_INVALID",
                            ),
                        )
                },
        ) { viewModel, _ ->
            fillForm(viewModel)
            viewModel.onIntent(ChangeEmailIntent.SubmitForm)
            runCurrent()

            assertEquals(ChangeEmailError.CurrentPasswordInvalid, viewModel.uiState.value.error)
        }

    @Test
    fun `new email equal to current email is rejected locally`() =
        withViewModel { viewModel, _ ->
            viewModel.onIntent(ChangeEmailIntent.SetNewEmail("alice@example.com"))
            viewModel.onIntent(ChangeEmailIntent.SetCurrentPassword("Current@123"))
            viewModel.onIntent(ChangeEmailIntent.SubmitForm)
            runCurrent()

            assertEquals(
                AccountFieldError.EmailSameAsCurrent,
                viewModel.uiState.value.visibleFieldErrors[AccountField.Email],
            )
        }

    @Test
    fun `resend updates challenge and clears code`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    resendEmailChangeResult =
                        Result.success(
                            EmailChangeStartResponse(
                                challengeId = "email-challenge-3",
                                maskedEmail = "a••••@test.com",
                                expiresAt = 1_700_000_600_000L,
                                resendAfterSeconds = 60,
                                nextStep = EmailChangeStep.VERIFY_OLD_EMAIL,
                            ),
                        )
                },
        ) { viewModel, repository ->
            fillForm(viewModel)
            viewModel.onIntent(ChangeEmailIntent.SubmitForm)
            runCurrent()
            viewModel.onIntent(ChangeEmailIntent.SetOtp("12345"))
            viewModel.onIntent(ChangeEmailIntent.ResendOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals("email-challenge-3", state.challengeId)
            assertEquals("", state.code)
            assertEquals(1, repository.resendEmailChangeCalls)
        }

    @Test
    fun `back to form clears challenge`() =
        withViewModel { viewModel, _ ->
            fillForm(viewModel)
            viewModel.onIntent(ChangeEmailIntent.SubmitForm)
            runCurrent()
            viewModel.onIntent(ChangeEmailIntent.BackToForm)

            val state = viewModel.uiState.value
            assertEquals(ChangeEmailStep.FORM, state.step)
            assertNull(state.challengeId)
            assertNull(state.error)
        }

    @Test
    fun `editing a field validates it immediately`() =
        withViewModel { viewModel, _ ->
            assertTrue(viewModel.uiState.value.visibleFieldErrors.isEmpty())
            viewModel.onIntent(ChangeEmailIntent.SetNewEmail("not-an-email"))

            assertEquals(
                AccountFieldError.EmailInvalid,
                viewModel.uiState.value.visibleFieldErrors[AccountField.Email],
            )
        }

    @Test
    fun `otp auto submits once and manual retry works after failure`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    verifyEmailChangeOldResult =
                        Result.failure(Failure.Transport.Unknown(RuntimeException("offline")))
                },
        ) { viewModel, repository ->
            fillForm(viewModel)
            viewModel.onIntent(ChangeEmailIntent.SubmitForm)
            runCurrent()
            viewModel.onIntent(ChangeEmailIntent.SetOtp("123456"))
            runCurrent()

            assertEquals(1, repository.verifyEmailChangeOldCalls)
            assertTrue(viewModel.uiState.value.error is ChangeEmailError.Failed)

            viewModel.onIntent(ChangeEmailIntent.SetOtp("123456"))
            runCurrent()
            assertEquals(1, repository.verifyEmailChangeOldCalls)

            viewModel.onIntent(ChangeEmailIntent.SubmitOtpOld)
            runCurrent()
            assertEquals(2, repository.verifyEmailChangeOldCalls)
        }

    @Test
    fun `auto submit follows the current otp step`() =
        withViewModel { viewModel, repository ->
            fillForm(viewModel)
            viewModel.onIntent(ChangeEmailIntent.SubmitForm)
            runCurrent()

            viewModel.onIntent(ChangeEmailIntent.SetOtp("123456"))
            runCurrent()
            assertEquals(ChangeEmailStep.OTP_NEW, viewModel.uiState.value.step)
            assertEquals(1, repository.verifyEmailChangeOldCalls)

            viewModel.onIntent(ChangeEmailIntent.SetOtp("123456"))
            runCurrent()
            assertEquals(ChangeEmailStep.SUCCESS, viewModel.uiState.value.step)
            assertEquals(1, repository.verifyEmailChangeNewCalls)
        }

    private fun fillForm(viewModel: ChangeEmailViewModel) {
        viewModel.onIntent(ChangeEmailIntent.SetNewEmail("new@example.com"))
        viewModel.onIntent(ChangeEmailIntent.SetCurrentPassword("Current@123"))
    }

    private fun TestScope.reachNewOtp(viewModel: ChangeEmailViewModel) {
        fillForm(viewModel)
        viewModel.onIntent(ChangeEmailIntent.SubmitForm)
        runCurrent()
        viewModel.onIntent(ChangeEmailIntent.SetOtp("123456"))
        viewModel.onIntent(ChangeEmailIntent.SubmitOtpOld)
        runCurrent()
        assertTrue(viewModel.uiState.value.step == ChangeEmailStep.OTP_NEW)
    }

    private fun withViewModel(
        repository: TestAuthRepository = TestAuthRepository(),
        block: suspend TestScope.(ChangeEmailViewModel, TestAuthRepository) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            repository.authState.value =
                AuthState.Authenticated(
                    UserProfile(
                        id = "user-1",
                        username = "alice",
                        email = "alice@example.com",
                    ),
                )
            val viewModel = ChangeEmailViewModel(repository)
            runCurrent()
            block(viewModel, repository)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
