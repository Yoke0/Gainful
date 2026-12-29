package com.yoke.gainful.feature.account.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.feature.account.components.calculatePasswordStrength
import com.yoke.gainful.feature.account.register.PasswordStrength
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChangePasswordViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ChangePasswordUiState())
    val uiState: StateFlow<ChangePasswordUiState> = _uiState.asStateFlow()

    fun onIntent(intent: ChangePasswordIntent) {
        when (intent) {
            is ChangePasswordIntent.SetCurrentPassword -> {
                _uiState.update { it.copy(currentPassword = intent.value, error = null) }
            }

            is ChangePasswordIntent.SetNewPassword -> {
                val changed = _uiState.value.newPassword != intent.value
                _uiState.update {
                    it.copy(
                        newPassword = intent.value,
                        passwordStrength = if (changed) calculatePasswordStrength(intent.value) else it.passwordStrength,
                        error = null,
                    )
                }
            }

            is ChangePasswordIntent.SetConfirmPassword -> {
                _uiState.update { it.copy(confirmPassword = intent.value, error = null) }
            }

            ChangePasswordIntent.ToggleCurrentVisibility -> {
                _uiState.update { it.copy(isCurrentVisible = !it.isCurrentVisible) }
            }

            ChangePasswordIntent.ToggleNewVisibility -> {
                _uiState.update { it.copy(isNewVisible = !it.isNewVisible) }
            }

            ChangePasswordIntent.ToggleConfirmVisibility -> {
                _uiState.update { it.copy(isConfirmVisible = !it.isConfirmVisible) }
            }

            ChangePasswordIntent.Submit -> {
                submit()
            }

            ChangePasswordIntent.ClearError -> {
                _uiState.update { it.copy(error = null) }
            }
        }
    }

    private fun submit() {
        val state = _uiState.value
        if (state.isLoading || state.success) return
        if (state.currentPassword.isBlank()) {
            _uiState.update { it.copy(error = ChangePasswordError.CurrentRequired) }
            return
        }
        if (state.newPassword.length < AccountRules.PASSWORD_MIN_LENGTH) {
            _uiState.update { it.copy(error = ChangePasswordError.NewTooShort) }
            return
        }
        if (state.newPassword.length > AccountRules.PASSWORD_MAX_LENGTH) {
            _uiState.update { it.copy(error = ChangePasswordError.NewTooLong) }
            return
        }
        if (state.newPassword == state.currentPassword) {
            _uiState.update { it.copy(error = ChangePasswordError.SameAsCurrent) }
            return
        }
        if (state.newPassword != state.confirmPassword) {
            _uiState.update { it.copy(error = ChangePasswordError.Mismatch) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.changePassword(state.currentPassword, state.newPassword)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(Failure.Transport.Unknown(e))
                }
            result.fold(
                onSuccess = {
                    try {
                        authRepository.refreshProfile()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // The change itself succeeded; a failed refresh is retried when security reloads.
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            success = true,
                            error = null,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = (error as? Failure ?: Failure.Transport.Unknown(error)).toChangePasswordError(),
                        )
                    }
                },
            )
        }
    }
}

data class ChangePasswordUiState(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isCurrentVisible: Boolean = false,
    val isNewVisible: Boolean = false,
    val isConfirmVisible: Boolean = false,
    val passwordStrength: PasswordStrength = PasswordStrength.WEAK,
    val isLoading: Boolean = false,
    val success: Boolean = false,
    val error: ChangePasswordError? = null,
)

sealed interface ChangePasswordIntent {
    data class SetCurrentPassword(val value: String) : ChangePasswordIntent

    data class SetNewPassword(val value: String) : ChangePasswordIntent

    data class SetConfirmPassword(val value: String) : ChangePasswordIntent

    data object ToggleCurrentVisibility : ChangePasswordIntent

    data object ToggleNewVisibility : ChangePasswordIntent

    data object ToggleConfirmVisibility : ChangePasswordIntent

    data object Submit : ChangePasswordIntent

    data object ClearError : ChangePasswordIntent
}

sealed interface ChangePasswordError {
    data object CurrentRequired : ChangePasswordError

    data object CurrentPasswordInvalid : ChangePasswordError

    data object NewTooShort : ChangePasswordError

    data object NewTooLong : ChangePasswordError

    data object SameAsCurrent : ChangePasswordError

    data object Mismatch : ChangePasswordError

    data object SessionExpired : ChangePasswordError

    data class Failed(val failure: Failure) : ChangePasswordError
}

private fun Failure.toChangePasswordError(): ChangePasswordError =
    when {
        this is Failure.Http && code == "CURRENT_PASSWORD_INVALID" -> {
            ChangePasswordError.CurrentPasswordInvalid
        }

        this is Failure.Http && status == HttpStatusCode.Unauthorized -> {
            ChangePasswordError.SessionExpired
        }

        else -> {
            ChangePasswordError.Failed(this)
        }
    }
