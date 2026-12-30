package com.yoke.gainful.feature.account.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.feature.account.components.calculatePasswordStrength
import com.yoke.gainful.feature.account.register.PasswordStrength
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
import com.yoke.gainful.feature.account.validation.AccountFormValidation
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
                _uiState.update { state ->
                    if (state.currentPassword == intent.value) {
                        state
                    } else {
                        state.copy(
                            currentPassword = intent.value,
                            error = null,
                            touchedFields = state.touchedFields + AccountField.CurrentPassword,
                        )
                    }
                }
            }

            is ChangePasswordIntent.SetNewPassword -> {
                val state = _uiState.value
                if (state.newPassword == intent.value) return
                val changed = state.newPassword != intent.value
                _uiState.update {
                    it.copy(
                        newPassword = intent.value,
                        passwordStrength = if (changed) calculatePasswordStrength(intent.value) else it.passwordStrength,
                        error = null,
                        touchedFields = it.touchedFields + AccountField.NewPassword,
                    )
                }
            }

            is ChangePasswordIntent.SetConfirmPassword -> {
                _uiState.update { state ->
                    if (state.confirmPassword == intent.value) {
                        state
                    } else {
                        state.copy(
                            confirmPassword = intent.value,
                            error = null,
                            touchedFields = state.touchedFields + AccountField.ConfirmPassword,
                        )
                    }
                }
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

            is ChangePasswordIntent.MarkFieldTouched -> {
                _uiState.update { state ->
                    if (intent.field !in ChangePasswordFields || intent.field in state.touchedFields) {
                        state
                    } else {
                        state.copy(touchedFields = state.touchedFields + intent.field)
                    }
                }
            }
        }
    }

    private fun submit() {
        val state = _uiState.value
        if (state.isLoading || state.success) return
        if (state.fieldErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    touchedFields = it.touchedFields + ChangePasswordFields,
                    validationAttempt = it.validationAttempt + 1,
                    error = null,
                )
            }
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
                            touchedFields = emptySet(),
                            validationAttempt = 0,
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
    val touchedFields: Set<AccountField> = emptySet(),
    val validationAttempt: Int = 0,
) {
    val fieldErrors: Map<AccountField, AccountFieldError>
        get() =
            buildMap {
                AccountFormValidation.currentPassword(currentPassword)?.let {
                    put(AccountField.CurrentPassword, it)
                }
                AccountFormValidation.newPasswordForChange(newPassword, currentPassword)?.let {
                    put(AccountField.NewPassword, it)
                }
                AccountFormValidation.confirmPassword(newPassword, confirmPassword)?.let {
                    put(AccountField.ConfirmPassword, it)
                }
            }

    val visibleFieldErrors: Map<AccountField, AccountFieldError>
        get() = fieldErrors.filterKeys { it in touchedFields }
}

sealed interface ChangePasswordIntent {
    data class SetCurrentPassword(val value: String) : ChangePasswordIntent

    data class SetNewPassword(val value: String) : ChangePasswordIntent

    data class SetConfirmPassword(val value: String) : ChangePasswordIntent

    data object ToggleCurrentVisibility : ChangePasswordIntent

    data object ToggleNewVisibility : ChangePasswordIntent

    data object ToggleConfirmVisibility : ChangePasswordIntent

    data object Submit : ChangePasswordIntent

    data class MarkFieldTouched(val field: AccountField) : ChangePasswordIntent

    data object ClearError : ChangePasswordIntent
}

sealed interface ChangePasswordError {
    data object CurrentPasswordInvalid : ChangePasswordError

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

private val ChangePasswordFields =
    setOf(
        AccountField.CurrentPassword,
        AccountField.NewPassword,
        AccountField.ConfirmPassword,
    )
