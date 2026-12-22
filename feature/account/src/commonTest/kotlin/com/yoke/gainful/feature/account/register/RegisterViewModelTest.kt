package com.yoke.gainful.feature.account.register

import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserState
import com.yoke.gainful.network.exception.RefreshProfileResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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

            assertEquals(RegisterError.PASSWORD_TOO_SHORT, viewModel.uiState.value.error)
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

            assertEquals(RegisterError.PASSWORD_TOO_LONG, viewModel.uiState.value.error)
        }

    @Test
    fun `username with invalid characters is rejected`() =
        withViewModel { viewModel ->
            fillValidForm(viewModel, username = "bad name")
            viewModel.onIntent(RegisterIntent.Submit)

            assertEquals(RegisterError.USERNAME_INVALID, viewModel.uiState.value.error)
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

    private fun withViewModel(block: suspend TestScope.(RegisterViewModel) -> Unit) =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                block(RegisterViewModel(FakeAuthRepository()))
            } finally {
                Dispatchers.resetMain()
            }
        }

    private class FakeAuthRepository : AuthRepository {
        override val userState = MutableStateFlow(UserState())
        override val userProfile = MutableStateFlow<UserProfile?>(null)
        override val avatarEmoji = MutableStateFlow<String?>(null)
        override val sessionExpired = MutableSharedFlow<String?>()

        override suspend fun login(
            username: String,
            password: String,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun register(
            nickname: String,
            email: String,
            password: String,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun logout() = Unit

        override suspend fun refreshProfile(): RefreshProfileResult = RefreshProfileResult.Success

        override suspend fun notifySessionExpired() = Unit

        override suspend fun setAvatarEmoji(emoji: String) = Unit

        override suspend fun uploadAvatar(
            imageBytes: ByteArray,
            fileName: String,
        ): Result<Unit> = Result.success(Unit)
    }
}
