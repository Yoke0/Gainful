package com.yoke.gainful.feature.account.security

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.ForgotPasswordResponse
import com.yoke.gainful.feature.account.FakeAccountSessionController
import com.yoke.gainful.feature.account.TestAuthRepository
import com.yoke.gainful.feature.account.navigation.AuthEntryCoordinator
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
class ForgotPasswordViewModelTest {
    @Test
    fun `email submission moves to otp`() =
        withViewModel { viewModel, repository, controller ->
            viewModel.onIntent(ForgotPasswordIntent.SetEmail("alice@example.com"))
            viewModel.onIntent(ForgotPasswordIntent.SubmitEmail)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(ForgotPasswordStep.OTP, state.step)
            assertEquals("forgot-challenge-1", state.challengeId)
            assertEquals("a••••@test.com", state.maskedEmail)
            assertEquals(0, repository.resetPasswordCalls)
        }

    @Test
    fun `otp verification moves to new password`() =
        withViewModel { viewModel, _, controller ->
            reachOtp(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetOtp("123456"))
            viewModel.onIntent(ForgotPasswordIntent.SubmitOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(ForgotPasswordStep.NEW_PASSWORD, state.step)
            assertEquals("ticket-1", state.resetTicket)
        }

    @Test
    fun `reset success defers the current session logout until completion`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    userProfile.value =
                        UserProfile(
                            id = "user-1",
                            username = "alice",
                            email = "alice@example.com",
                        )
                },
        ) { viewModel, repository, controller ->
            reachNewPassword(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetNewPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SetConfirmPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SubmitNewPassword)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(ForgotPasswordStep.SUCCESS, state.step)
            assertNull(state.error)
            assertEquals(true, state.currentAccountReset)
            assertEquals(false, state.completed)
            assertEquals(0, controller.endSessionCalls)
            assertEquals(1, repository.refreshProfileIfStaleCalls)

            viewModel.onIntent(ForgotPasswordIntent.Complete)
            runCurrent()

            assertEquals(true, viewModel.uiState.value.completed)
            assertEquals(1, controller.endSessionCalls)
        }

    @Test
    fun `reset success keeps the current session when resetting another account`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    userProfile.value =
                        UserProfile(
                            id = "user-1",
                            username = "bob",
                            email = "bob@example.com",
                        )
                },
        ) { viewModel, repository, controller ->
            reachNewPassword(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetNewPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SetConfirmPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SubmitNewPassword)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(ForgotPasswordStep.SUCCESS, state.step)
            assertEquals(false, state.currentAccountReset)
            assertEquals(0, controller.endSessionCalls)

            viewModel.onIntent(ForgotPasswordIntent.Complete)
            runCurrent()

            assertEquals(true, viewModel.uiState.value.completed)
            assertEquals(0, controller.endSessionCalls)
        }

    @Test
    fun `reset success does not log out when there is no current profile`() =
        withViewModel { viewModel, repository, controller ->
            reachNewPassword(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetNewPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SetConfirmPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SubmitNewPassword)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(ForgotPasswordStep.SUCCESS, state.step)
            assertEquals(false, state.currentAccountReset)
            assertEquals(0, controller.endSessionCalls)

            viewModel.onIntent(ForgotPasswordIntent.Complete)
            runCurrent()

            assertEquals(true, viewModel.uiState.value.completed)
            assertEquals(0, controller.endSessionCalls)
        }

    @Test
    fun `blank current profile email forces a refresh before reset`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    userProfile.value =
                        UserProfile(
                            id = "user-1",
                            username = "alice",
                            email = "",
                        )
                },
        ) { viewModel, repository, controller ->
            reachNewPassword(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetNewPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SetConfirmPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SubmitNewPassword)
            runCurrent()

            assertEquals(1, repository.refreshProfileCalls)
            assertEquals(false, viewModel.uiState.value.currentAccountReset)
        }

    @Test
    fun `completing a current account reset requests login with the target email`() {
        val coordinator = AuthEntryCoordinator()
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    userProfile.value =
                        UserProfile(
                            id = "user-1",
                            username = "alice",
                            email = "alice@example.com",
                        )
                },
            coordinator = coordinator,
        ) { viewModel, repository, controller ->
            reachNewPassword(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetNewPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SetConfirmPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SubmitNewPassword)
            runCurrent()
            viewModel.onIntent(ForgotPasswordIntent.Complete)
            runCurrent()

            assertEquals(1, controller.endSessionCalls)
            assertEquals("alice@example.com", coordinator.pendingLoginEmail.value)
        }
    }

    @Test
    fun `initial email is applied only when the field is empty`() =
        withViewModel { viewModel, _, controller ->
            viewModel.onIntent(ForgotPasswordIntent.SetInitialEmail("alice@example.com"))
            assertEquals("alice@example.com", viewModel.uiState.value.email)

            viewModel.onIntent(ForgotPasswordIntent.SetEmail("bob@example.com"))
            viewModel.onIntent(ForgotPasswordIntent.SetInitialEmail("alice@example.com"))
            assertEquals("bob@example.com", viewModel.uiState.value.email)
        }

    @Test
    fun `invalid otp exposes remaining attempts and clears the code`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    verifyPasswordResetResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.BadRequest,
                                message = "Invalid code",
                                code = "VERIFICATION_INVALID",
                                attemptsRemaining = 3,
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            reachOtp(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetOtp("123456"))
            viewModel.onIntent(ForgotPasswordIntent.SubmitOtp)
            runCurrent()

            assertEquals(ForgotPasswordError.OtpInvalid(3), viewModel.uiState.value.error)
            assertEquals("", viewModel.uiState.value.code)
        }

    @Test
    fun `resend updates the challenge and clears the code`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    resendPasswordResetResult =
                        Result.success(
                            ForgotPasswordResponse(
                                challengeId = "forgot-challenge-2",
                                maskedEmail = "a••••@test.com",
                                expiresAt = 1_700_000_600_000L,
                                resendAfterSeconds = 60,
                            ),
                        )
                },
        ) { viewModel, repository, controller ->
            reachOtp(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetOtp("12345"))
            viewModel.onIntent(ForgotPasswordIntent.ResendOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals("forgot-challenge-2", state.challengeId)
            assertEquals("", state.code)
            assertEquals(1, repository.resendPasswordResetCalls)
        }

    @Test
    fun `invalid email is rejected locally`() =
        withViewModel { viewModel, _, controller ->
            viewModel.onIntent(ForgotPasswordIntent.SetEmail("not-an-email"))
            viewModel.onIntent(ForgotPasswordIntent.SubmitEmail)
            runCurrent()

            assertEquals(
                AccountFieldError.EmailInvalid,
                viewModel.uiState.value.visibleFieldErrors[AccountField.Email],
            )
        }

    @Test
    fun `editing a field validates it immediately`() =
        withViewModel { viewModel, _, _ ->
            assertTrue(viewModel.uiState.value.visibleFieldErrors.isEmpty())
            viewModel.onIntent(ForgotPasswordIntent.SetEmail("not-an-email"))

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
                    verifyPasswordResetResult =
                        Result.failure(Failure.Transport.Unknown(RuntimeException("offline")))
                },
        ) { viewModel, repository, _ ->
            reachOtp(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetOtp("123456"))
            runCurrent()

            assertEquals(1, repository.verifyPasswordResetCalls)
            assertTrue(viewModel.uiState.value.error is ForgotPasswordError.Failed)

            viewModel.onIntent(ForgotPasswordIntent.SetOtp("123456"))
            runCurrent()
            assertEquals(1, repository.verifyPasswordResetCalls)

            viewModel.onIntent(ForgotPasswordIntent.SubmitOtp)
            runCurrent()
            assertEquals(2, repository.verifyPasswordResetCalls)
        }

    @Test
    fun `new password mismatch is rejected locally`() =
        withViewModel { viewModel, repository, _ ->
            reachNewPassword(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetNewPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SetConfirmPassword("OtherPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SubmitNewPassword)

            assertEquals(
                AccountFieldError.PasswordMismatch,
                viewModel.uiState.value.visibleFieldErrors[AccountField.ConfirmPassword],
            )
            assertEquals(0, repository.resetPasswordCalls)
        }

    @Test
    fun `confirmation mismatch shows before the field loses focus`() =
        withViewModel { viewModel, _, _ ->
            reachNewPassword(viewModel)
            viewModel.onIntent(ForgotPasswordIntent.SetNewPassword("NewPass@123"))
            viewModel.onIntent(ForgotPasswordIntent.SetConfirmPassword("OtherPass@123"))

            assertEquals(
                AccountFieldError.PasswordMismatch,
                viewModel.uiState.value.visibleFieldErrors[AccountField.ConfirmPassword],
            )
        }

    private fun TestScope.reachOtp(viewModel: ForgotPasswordViewModel) {
        viewModel.onIntent(ForgotPasswordIntent.SetEmail("alice@example.com"))
        viewModel.onIntent(ForgotPasswordIntent.SubmitEmail)
        runCurrent()
    }

    private fun TestScope.reachNewPassword(viewModel: ForgotPasswordViewModel) {
        reachOtp(viewModel)
        viewModel.onIntent(ForgotPasswordIntent.SetOtp("123456"))
        viewModel.onIntent(ForgotPasswordIntent.SubmitOtp)
        runCurrent()
    }

    private fun withViewModel(
        repository: TestAuthRepository = TestAuthRepository(),
        controller: FakeAccountSessionController = FakeAccountSessionController(),
        coordinator: AuthEntryCoordinator? = null,
        block: suspend TestScope.(ForgotPasswordViewModel, TestAuthRepository, FakeAccountSessionController) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val viewModel = ForgotPasswordViewModel(repository, controller, coordinator)
            runCurrent()
            block(viewModel, repository, controller)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
