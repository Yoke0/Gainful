package com.yoke.gainful.feature.account.register

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.api.rest.RegistrationConflictDetails
import com.yoke.gainful.data.account.GuestTransactionImportSource
import com.yoke.gainful.feature.account.FakeAccountSessionController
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RegisterViewModelTest {
    @Test
    fun `password shorter than eight characters is rejected`() =
        withViewModel { viewModel, repository, controller ->
            fillValidForm(viewModel, password = "1234567")
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(
                AccountFieldError.PasswordTooShort,
                viewModel.uiState.value.visibleFieldErrors[AccountField.NewPassword],
            )
            assertEquals(0, controller.startRegistrationCalls)
        }

    @Test
    fun `password of eight characters starts verification`() =
        withViewModel { viewModel, repository, controller ->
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
        withViewModel { viewModel, repository, controller ->
            fillValidForm(viewModel, password = "a".repeat(129))
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(
                AccountFieldError.PasswordTooLong,
                viewModel.uiState.value.visibleFieldErrors[AccountField.NewPassword],
            )
        }

    @Test
    fun `username with invalid characters is rejected`() =
        withViewModel { viewModel, repository, controller ->
            fillValidForm(viewModel, username = "bad name")
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(
                AccountFieldError.UsernameInvalid,
                viewModel.uiState.value.visibleFieldErrors[AccountField.Username],
            )
        }

    @Test
    fun `chinese username is rejected`() =
        withViewModel { viewModel, repository, controller ->
            fillValidForm(viewModel, username = "测试_user-1")
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(
                AccountFieldError.UsernameInvalid,
                viewModel.uiState.value.visibleFieldErrors[AccountField.Username],
            )
            assertEquals(0, controller.startRegistrationCalls)
        }

    @Test
    fun `password strength length threshold is eight characters`() =
        withViewModel { viewModel, repository, controller ->
            viewModel.onIntent(RegisterIntent.SetPassword("Abcdef1"))
            assertEquals(PasswordStrength.FAIR, viewModel.uiState.value.passwordStrength)

            viewModel.onIntent(RegisterIntent.SetPassword("Abcdefg1"))
            assertEquals(PasswordStrength.MEDIUM, viewModel.uiState.value.passwordStrength)
        }

    @Test
    fun `registration conflict maps to conflict`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.Conflict,
                                message = "Conflict",
                                code = "REGISTRATION_CONFLICT",
                                conflict =
                                    RegistrationConflictDetails(
                                        emailRegistered = true,
                                        usernameRegistered = false,
                                    ),
                            ),
                        )
                },
        ) { viewModel, repository, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.CONFLICT, state.step)
            assertNull(state.error)
            assertEquals(RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false), state.conflict)
        }

    @Test
    fun `start conflict enters conflict state without otp challenge`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = false, usernameRegistered = true),
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.CONFLICT, state.step)
            assertNull(state.challengeId)
            assertNull(state.maskedEmail)
            assertNull(state.error)
            assertEquals(RegistrationConflictDetails(emailRegistered = false, usernameRegistered = true), state.conflict)
        }

    @Test
    fun `verify race conflict clears otp state and enters conflict`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    verifyRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            viewModel.onIntent(RegisterIntent.SubmitOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.CONFLICT, state.step)
            assertNull(state.challengeId)
            assertNull(state.error)
            assertEquals("", state.code)
            assertEquals(RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true), state.conflict)
        }

    @Test
    fun `unknown conflict still enters conflict state`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.Conflict,
                                message = "Username or email already exists",
                                code = "REGISTRATION_CONFLICT",
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.CONFLICT, state.step)
            assertNull(state.conflict)
        }

    @Test
    fun `non registration conflict is not treated as registration conflict`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.Conflict,
                                message = "Email unavailable",
                                code = "EMAIL_UNAVAILABLE",
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.FORM, state.step)
            assertTrue(state.error is RegisterError.Failed)
        }

    @Test
    fun `edit registration returns to form with precise conflict details`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            fillValidForm(viewModel, username = "taken_user", email = "taken@test.com")
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.EditRegistration)

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.FORM, state.step)
            assertEquals("taken_user", state.username)
            assertEquals("taken@test.com", state.email)
            assertNull(state.conflict)
            assertEquals(
                RegisterError.Conflict(
                    RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                ),
                state.error,
            )
        }

    @Test
    fun `back to form from conflict clears conflict state and preserves fields`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false),
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.BackToForm)

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.FORM, state.step)
            assertNull(state.conflict)
            assertNull(state.error)
            assertEquals("testuser", state.username)
            assertEquals("test@test.com", state.email)
        }

    @Test
    fun `re-reporting unchanged fields preserves conflict field errors`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.EditRegistration)
            val form = viewModel.uiState.value

            viewModel.onIntent(RegisterIntent.SetUsername(form.username))
            viewModel.onIntent(RegisterIntent.SetEmail(form.email))
            viewModel.onIntent(RegisterIntent.SetPassword(form.password))
            viewModel.onIntent(RegisterIntent.SetConfirmPassword(form.confirmPassword))

            assertEquals(
                RegisterError.Conflict(
                    RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                ),
                viewModel.uiState.value.error,
            )
        }

    @Test
    fun `editing one conflicting field keeps the other conflict error`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.EditRegistration)

            viewModel.onIntent(RegisterIntent.SetUsername("new_user"))

            assertEquals(
                RegisterError.Conflict(
                    RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false),
                ),
                viewModel.uiState.value.error,
            )

            viewModel.onIntent(RegisterIntent.SetEmail("new@test.com"))
            assertNull(viewModel.uiState.value.error)
        }

    @Test
    fun `editing non-conflicting fields keeps conflict errors`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false),
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.EditRegistration)

            viewModel.onIntent(RegisterIntent.SetPassword("Another@123"))
            viewModel.onIntent(RegisterIntent.SetConfirmPassword("Another@123"))

            assertEquals(
                RegisterError.Conflict(
                    RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false),
                ),
                viewModel.uiState.value.error,
            )
        }

    @Test
    fun `resend conflict enters conflict state`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    resendRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.ResendOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.CONFLICT, state.step)
            assertEquals(
                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                state.conflict,
            )
            assertNull(state.challengeId)
        }

    @Test
    fun `submit without resolving conflict is blocked`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                            ),
                        )
                },
        ) { viewModel, repository, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.EditRegistration)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(1, controller.startRegistrationCalls)
            assertEquals(RegisterStep.FORM, state.step)
            assertTrue(state.conflictEditRequired)
            assertEquals(
                RegisterError.Conflict(
                    RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                ),
                state.error,
            )
        }

    @Test
    fun `submit after resolving all conflict fields retries start`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
                            ),
                        )
                },
        ) { viewModel, repository, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.EditRegistration)
            viewModel.onIntent(RegisterIntent.SetUsername("new_user"))
            viewModel.onIntent(RegisterIntent.SetEmail("new@test.com"))
            controller.startRegistrationResult =
                Result.success(
                    RegisterStartResponse(
                        challengeId = "challenge-2",
                        maskedEmail = "n••••@test.com",
                        expiresAt = 1_700_000_600_000L,
                        resendAfterSeconds = 60,
                    ),
                )
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(2, controller.startRegistrationCalls)
            assertEquals(RegisterStep.VERIFY, state.step)
            assertFalse(state.conflictEditRequired)
            assertNull(state.conflictSnapshot)
        }

    @Test
    fun `editing only a non-conflicting field does not resolve conflict`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false),
                            ),
                        )
                },
        ) { viewModel, repository, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.EditRegistration)
            viewModel.onIntent(RegisterIntent.SetPassword("Another@123"))
            viewModel.onIntent(RegisterIntent.SetConfirmPassword("Another@123"))
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertEquals(1, controller.startRegistrationCalls)
            assertTrue(viewModel.uiState.value.conflictEditRequired)
        }

    @Test
    fun `email conflict matching the current account is detected`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false),
                            ),
                        )
                },
        ) { viewModel, repository, controller ->
            repository.userProfile.value =
                UserProfile(
                    id = "user-1",
                    username = "testuser",
                    email = "test@test.com",
                )
            fillValidForm(viewModel, email = "Test@Test.com")
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.CONFLICT, state.step)
            assertTrue(state.conflictMatchesCurrentEmail)
            assertEquals(1, repository.refreshProfileIfStaleCalls)
        }

    @Test
    fun `blank current profile email forces a refresh before conflict detection`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false),
                            ),
                        )
                },
        ) { viewModel, repository, controller ->
            repository.userProfile.value =
                UserProfile(
                    id = "user-1",
                    username = "testuser",
                    email = "",
                )
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertEquals(1, repository.refreshProfileCalls)
            assertEquals(false, viewModel.uiState.value.conflictMatchesCurrentEmail)
        }

    @Test
    fun `rate limit maps to failed with the server failure`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.TooManyRequests,
                                message = "Too many requests",
                                retryAfter = 30,
                            ),
                        )
                },
        ) { viewModel, repository, controller ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            val error = viewModel.uiState.value.error
            assertTrue(error is RegisterError.Failed)
            assertEquals(HttpStatusCode.TooManyRequests, (error.failure as Failure.Http).status)
        }

    @Test
    fun `incomplete otp is rejected locally`() =
        withViewModel { viewModel, repository, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("12345"))
            viewModel.onIntent(RegisterIntent.SubmitOtp)

            assertEquals(RegisterError.OtpIncomplete, viewModel.uiState.value.error)
            assertEquals(0, controller.verifyRegistrationCalls)
        }

    @Test
    fun `invalid otp exposes remaining attempts and clears the code`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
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
        ) { viewModel, repository, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            viewModel.onIntent(RegisterIntent.SubmitOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterError.OtpInvalid(4), state.error)
            assertEquals("", state.code)
            assertEquals(1, controller.verifyRegistrationCalls)
        }

    @Test
    fun `expired and locked verification codes map to their states`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
                    verifyRegistrationResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.BadRequest,
                                message = "Expired",
                                code = "VERIFICATION_EXPIRED",
                            ),
                        )
                },
        ) { viewModel, repository, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            viewModel.onIntent(RegisterIntent.SubmitOtp)
            runCurrent()

            assertEquals(RegisterError.OtpExpired, viewModel.uiState.value.error)
        }

    @Test
    fun `successful otp verification moves to the success step`() =
        withViewModel { viewModel, repository, controller ->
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
        withViewModel { viewModel, repository, controller ->
            reachSuccess(viewModel)
            viewModel.onIntent(RegisterIntent.EnterApp)
            runCurrent()

            assertTrue(viewModel.uiState.value.registerSuccess)
            assertEquals(1, controller.commitVerifiedAccountCalls)
        }

    @Test
    fun `guest transactions prompt before leaving registration`() =
        withViewModel(importer = FakeGuestTransactionImporter(count = 3)) { viewModel, _, _ ->
            reachSuccess(viewModel)
            viewModel.onIntent(RegisterIntent.EnterApp)
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.showGuestImportPrompt)
            assertEquals(3, state.guestTransactionCount)
            assertFalse(state.registerSuccess)

            viewModel.onIntent(RegisterIntent.SkipGuestImport)
            runCurrent()

            assertFalse(viewModel.uiState.value.showGuestImportPrompt)
            assertTrue(viewModel.uiState.value.registerSuccess)
        }

    @Test
    fun `importing guest transactions targets the newly registered account`() {
        val importer = FakeGuestTransactionImporter(count = 2)
        withViewModel(importer = importer) { viewModel, _, _ ->
            reachSuccess(viewModel)
            viewModel.onIntent(RegisterIntent.EnterApp)
            runCurrent()

            viewModel.onIntent(RegisterIntent.ImportGuestTransactions)
            runCurrent()

            val state = viewModel.uiState.value
            assertFalse(state.showGuestImportPrompt)
            assertTrue(state.registerSuccess)
            assertEquals("user-1", importer.importedAccountId)
        }
    }

    @Test
    fun `resend updates the challenge and clears the code`() =
        withViewModel(
            repository = TestAuthRepository(),
            controller =
                FakeAccountSessionController().apply {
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
        ) { viewModel, repository, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("12345"))
            viewModel.onIntent(RegisterIntent.ResendOtp)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals("challenge-2", state.challengeId)
            assertEquals("", state.code)
            assertEquals(1, controller.resendRegistrationCalls)
        }

    @Test
    fun `back to form cancels the pending registration`() =
        withViewModel { viewModel, repository, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.BackToForm)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(RegisterStep.FORM, state.step)
            assertNull(state.challengeId)
            assertEquals(1, controller.cancelVerificationCalls)
        }

    @Test
    fun `duplicate form submit is ignored after entering verification`() =
        withViewModel { viewModel, repository, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertEquals(1, controller.startRegistrationCalls)
            assertEquals(RegisterStep.VERIFY, viewModel.uiState.value.step)
        }

    @Test
    fun `editing a field validates it immediately`() =
        withViewModel { viewModel, _, _ ->
            assertTrue(viewModel.uiState.value.visibleFieldErrors.isEmpty())
            viewModel.onIntent(RegisterIntent.SetUsername("a"))

            assertEquals(
                AccountFieldError.UsernameInvalid,
                viewModel.uiState.value.visibleFieldErrors[AccountField.Username],
            )
        }

    @Test
    fun `invalid email mismatch and agreement errors block registration`() =
        withViewModel { viewModel, _, controller ->
            fillValidForm(viewModel, email = "not-an-email")
            viewModel.onIntent(RegisterIntent.SetConfirmPassword("different"))
            viewModel.onIntent(RegisterIntent.ToggleAgreement)
            viewModel.onIntent(RegisterIntent.Submit)

            val errors = viewModel.uiState.value.visibleFieldErrors
            assertEquals(AccountFieldError.EmailInvalid, errors[AccountField.Email])
            assertEquals(AccountFieldError.PasswordMismatch, errors[AccountField.ConfirmPassword])
            assertEquals(AccountFieldError.Required, errors[AccountField.Agreement])
            assertEquals(0, controller.startRegistrationCalls)
        }

    @Test
    fun `whitespace password of valid length starts verification`() =
        withViewModel { viewModel, _, controller ->
            fillValidForm(viewModel, password = "        ")
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()

            assertEquals(RegisterStep.VERIFY, viewModel.uiState.value.step)
            assertEquals(1, controller.startRegistrationCalls)
        }

    @Test
    fun `confirmation mismatch shows before the field loses focus`() =
        withViewModel { viewModel, _, _ ->
            viewModel.onIntent(RegisterIntent.SetPassword("12345678"))
            viewModel.onIntent(RegisterIntent.SetConfirmPassword("1234567"))

            assertEquals(
                AccountFieldError.PasswordMismatch,
                viewModel.uiState.value.visibleFieldErrors[AccountField.ConfirmPassword],
            )
        }

    @Test
    fun `otp auto submits once and manual retry works after failure`() =
        withViewModel(
            controller =
                FakeAccountSessionController().apply {
                    verifyRegistrationResult =
                        Result.failure(Failure.Transport.Unknown(RuntimeException("offline")))
                },
        ) { viewModel, _, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            runCurrent()

            assertEquals(1, controller.verifyRegistrationCalls)
            assertTrue(viewModel.uiState.value.error is RegisterError.Failed)
            assertEquals("123456", viewModel.uiState.value.code)

            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            runCurrent()
            assertEquals(1, controller.verifyRegistrationCalls)

            viewModel.onIntent(RegisterIntent.SubmitOtp)
            runCurrent()
            assertEquals(2, controller.verifyRegistrationCalls)

            viewModel.onIntent(RegisterIntent.SetOtp("12345"))
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            runCurrent()
            assertEquals(3, controller.verifyRegistrationCalls)
        }

    @Test
    fun `invalid otp clears the code so the next complete code auto submits again`() =
        withViewModel(
            controller =
                FakeAccountSessionController().apply {
                    verifyRegistrationResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.BadRequest,
                                message = "Invalid code",
                                code = "VERIFICATION_INVALID",
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            runCurrent()

            assertEquals("", viewModel.uiState.value.code)
            assertTrue(viewModel.uiState.value.error is RegisterError.OtpInvalid)

            viewModel.onIntent(RegisterIntent.SetOtp("654321"))
            runCurrent()
            assertEquals(2, controller.verifyRegistrationCalls)
        }

    @Test
    fun `resend resets auto submit for the new challenge`() =
        withViewModel(
            controller =
                FakeAccountSessionController().apply {
                    verifyRegistrationResult =
                        Result.failure(Failure.Transport.Unknown(RuntimeException("offline")))
                    resendRegistrationResult =
                        Result.success(
                            RegisterStartResponse(
                                challengeId = "challenge-2",
                                maskedEmail = "t••••@test.com",
                                expiresAt = 1_700_000_600_000L,
                                resendAfterSeconds = 0,
                            ),
                        )
                },
        ) { viewModel, _, controller ->
            startVerification(viewModel)
            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            runCurrent()
            assertEquals(1, controller.verifyRegistrationCalls)

            viewModel.onIntent(RegisterIntent.ResendOtp)
            runCurrent()
            assertEquals("challenge-2", viewModel.uiState.value.challengeId)

            viewModel.onIntent(RegisterIntent.SetOtp("123456"))
            runCurrent()
            assertEquals(2, controller.verifyRegistrationCalls)
        }

    @Test
    fun `local validation failure preserves the registration conflict markers`() =
        withViewModel(
            controller =
                FakeAccountSessionController().apply {
                    startRegistrationResult =
                        Result.failure(
                            conflictFailure(
                                RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false),
                            ),
                        )
                },
        ) { viewModel, _, _ ->
            fillValidForm(viewModel)
            viewModel.onIntent(RegisterIntent.Submit)
            runCurrent()
            viewModel.onIntent(RegisterIntent.EditRegistration)
            viewModel.onIntent(RegisterIntent.SetPassword("short"))
            viewModel.onIntent(RegisterIntent.SetConfirmPassword("short"))
            viewModel.onIntent(RegisterIntent.Submit)

            assertTrue(viewModel.uiState.value.error is RegisterError.Conflict)
            assertEquals(
                AccountFieldError.PasswordTooShort,
                viewModel.uiState.value.visibleFieldErrors[AccountField.NewPassword],
            )

            viewModel.onIntent(RegisterIntent.SetPassword("12345678"))
            viewModel.onIntent(RegisterIntent.SetConfirmPassword("12345678"))
            viewModel.onIntent(RegisterIntent.Submit)

            val state = viewModel.uiState.value
            assertTrue(state.conflictEditRequired)
            assertTrue(state.error is RegisterError.Conflict)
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

    private fun conflictFailure(details: RegistrationConflictDetails): Failure.Http =
        Failure.Http(
            status = HttpStatusCode.Conflict,
            message = "Username or email already exists",
            code = "REGISTRATION_CONFLICT",
            conflict = details,
        )

    private fun withViewModel(
        repository: TestAuthRepository = TestAuthRepository(),
        controller: FakeAccountSessionController = FakeAccountSessionController(),
        importer: GuestTransactionImportSource = FakeGuestTransactionImporter(count = 0),
        block: suspend TestScope.(RegisterViewModel, TestAuthRepository, FakeAccountSessionController) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val viewModel = RegisterViewModel(repository, controller, importer)
            runCurrent()
            block(viewModel, repository, controller)
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private class FakeGuestTransactionImporter(
    private val count: Int,
) : GuestTransactionImportSource {
    var importedAccountId: String? = null
        private set

    override suspend fun guestTransactionCount(): Int = count

    override suspend fun importGuestTransactions(targetAccountId: String): Int {
        importedAccountId = targetAccountId
        return count
    }
}
