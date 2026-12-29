package com.yoke.gainful.feature.account.security

import com.yoke.gainful.api.rest.Failure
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

            assertEquals(ChangePasswordError.SameAsCurrent, viewModel.uiState.value.error)
            assertEquals(0, repository.refreshProfileCalls)
            assertEquals(0, repository.refreshProfileIfStaleCalls)
        }

    @Test
    fun `mismatched confirmation is rejected locally`() =
        withViewModel { viewModel, _ ->
            fill(viewModel, current = "OldPass@123", new = "NewPass@123", confirm = "OtherPass@123")
            viewModel.onIntent(ChangePasswordIntent.Submit)
            runCurrent()

            assertEquals(ChangePasswordError.Mismatch, viewModel.uiState.value.error)
        }

    @Test
    fun `short new password is rejected locally`() =
        withViewModel { viewModel, _ ->
            fill(viewModel, current = "OldPass@123", new = "Short1", confirm = "Short1")
            viewModel.onIntent(ChangePasswordIntent.Submit)
            runCurrent()

            assertEquals(ChangePasswordError.NewTooShort, viewModel.uiState.value.error)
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
