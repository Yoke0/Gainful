package com.yoke.gainful.feature.account.security

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.feature.account.TestAuthRepository
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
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
class ChangePasswordViewModelTest {
    @Test
    fun `successful change marks success and refreshes profile`() =
        withViewModel { viewModel, repository ->
            fill(viewModel, current = "OldPass@123", new = "NewPass@123")
            viewModel.onIntent(ChangePasswordIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.success)
            assertFalse(state.isLoading)
            assertNull(state.error)
            assertEquals(1, repository.refreshProfileCalls)
            assertEquals(0, repository.refreshProfileIfStaleCalls)
        }

    @Test
    fun `wrong current password maps to current password invalid`() =
        withViewModel(
            repository =
                TestAuthRepository().apply {
                    changePasswordResult =
                        Result.failure(
                            Failure.Http(
                                status = HttpStatusCode.BadRequest,
                                message = "Current password is incorrect",
                                code = "CURRENT_PASSWORD_INVALID",
                            ),
                        )
                },
        ) { viewModel, _ ->
            fill(viewModel, current = "WrongPass@123", new = "NewPass@123")
            viewModel.onIntent(ChangePasswordIntent.Submit)
            runCurrent()

            assertEquals(ChangePasswordError.CurrentPasswordInvalid, viewModel.uiState.value.error)
            assertFalse(viewModel.uiState.value.success)
        }

    @Test
    fun `new password equal to current is rejected locally`() =
        withViewModel { viewModel, repository ->
            fill(viewModel, current = "SamePass@123", new = "SamePass@123")
            viewModel.onIntent(ChangePasswordIntent.Submit)
            runCurrent()

            assertEquals(
                AccountFieldError.PasswordSameAsCurrent,
                viewModel.uiState.value.visibleFieldErrors[AccountField.NewPassword],
            )
            assertEquals(0, repository.refreshProfileCalls)
            assertEquals(0, repository.refreshProfileIfStaleCalls)
        }

    @Test
    fun `mismatched confirmation is rejected locally`() =
        withViewModel { viewModel, _ ->
            fill(viewModel, current = "OldPass@123", new = "NewPass@123", confirm = "OtherPass@123")
            viewModel.onIntent(ChangePasswordIntent.Submit)
            runCurrent()

            assertEquals(
                AccountFieldError.PasswordMismatch,
                viewModel.uiState.value.visibleFieldErrors[AccountField.ConfirmPassword],
            )
        }

    @Test
    fun `short new password is rejected locally`() =
        withViewModel { viewModel, _ ->
            fill(viewModel, current = "OldPass@123", new = "Short1", confirm = "Short1")
            viewModel.onIntent(ChangePasswordIntent.Submit)
            runCurrent()

            assertEquals(
                AccountFieldError.PasswordTooShort,
                viewModel.uiState.value.visibleFieldErrors[AccountField.NewPassword],
            )
        }

    @Test
    fun `field errors stay hidden until the field is touched`() =
        withViewModel { viewModel, _ ->
            viewModel.onIntent(ChangePasswordIntent.SetCurrentPassword(""))

            assertTrue(viewModel.uiState.value.visibleFieldErrors.isEmpty())

            viewModel.onIntent(ChangePasswordIntent.MarkFieldTouched(AccountField.CurrentPassword))

            assertEquals(
                AccountFieldError.Required,
                viewModel.uiState.value.visibleFieldErrors[AccountField.CurrentPassword],
            )
        }

    @Test
    fun `clearing a field validates it immediately`() =
        withViewModel { viewModel, _ ->
            assertTrue(viewModel.uiState.value.visibleFieldErrors.isEmpty())
            viewModel.onIntent(ChangePasswordIntent.SetCurrentPassword("OldPass@123"))
            assertTrue(viewModel.uiState.value.visibleFieldErrors.isEmpty())
            viewModel.onIntent(ChangePasswordIntent.SetCurrentPassword(""))

            assertEquals(
                AccountFieldError.Required,
                viewModel.uiState.value.visibleFieldErrors[AccountField.CurrentPassword],
            )
        }

    @Test
    fun `overlong current password is rejected locally`() =
        withViewModel { viewModel, repository ->
            fill(viewModel, current = "a".repeat(129), new = "NewPass@123")
            viewModel.onIntent(ChangePasswordIntent.Submit)
            runCurrent()

            assertEquals(
                AccountFieldError.PasswordTooLong,
                viewModel.uiState.value.visibleFieldErrors[AccountField.CurrentPassword],
            )
            assertEquals(0, repository.changePasswordCalls)
        }

    @Test
    fun `whitespace current password is sent to the repository`() =
        withViewModel { viewModel, repository ->
            fill(viewModel, current = "        ", new = "NewPass@123")
            viewModel.onIntent(ChangePasswordIntent.Submit)
            runCurrent()

            assertEquals(1, repository.changePasswordCalls)
        }

    @Test
    fun `confirmation mismatch shows before the field loses focus`() =
        withViewModel { viewModel, _ ->
            fill(viewModel, current = "OldPass@123", new = "NewPass@123", confirm = "OtherPass@123")

            assertEquals(
                AccountFieldError.PasswordMismatch,
                viewModel.uiState.value.visibleFieldErrors[AccountField.ConfirmPassword],
            )
        }

    private fun fill(
        viewModel: ChangePasswordViewModel,
        current: String,
        new: String,
        confirm: String = new,
    ) {
        viewModel.onIntent(ChangePasswordIntent.SetCurrentPassword(current))
        viewModel.onIntent(ChangePasswordIntent.SetNewPassword(new))
        viewModel.onIntent(ChangePasswordIntent.SetConfirmPassword(confirm))
    }

    private fun withViewModel(
        repository: TestAuthRepository = TestAuthRepository(),
        block: suspend TestScope.(ChangePasswordViewModel, TestAuthRepository) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val viewModel = ChangePasswordViewModel(repository)
            runCurrent()
            block(viewModel, repository)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
