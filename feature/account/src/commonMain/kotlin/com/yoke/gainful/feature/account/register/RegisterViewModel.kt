package com.yoke.gainful.feature.account.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.AccountRules
import com.yoke.gainful.api.Failure
import com.yoke.gainful.data.repository.AccountSwitchResult
import com.yoke.gainful.data.repository.AuthActionResult
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.feature.account.components.AccountSwitchPrompt
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RegisterViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    fun onIntent(intent: RegisterIntent) {
        when (intent) {
            is RegisterIntent.SetNickname -> {
                _uiState.update { it.copy(nickname = intent.value) }
            }

            is RegisterIntent.SetEmail -> {
                _uiState.update { it.copy(email = intent.value) }
            }

            is RegisterIntent.SetPassword -> {
                _uiState.update { it.copy(password = intent.value) }
                updatePasswordStrength(intent.value)
            }

            is RegisterIntent.SetConfirmPassword -> {
                _uiState.update { it.copy(confirmPassword = intent.value) }
            }

            is RegisterIntent.TogglePasswordVisibility -> {
                _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
            }

            is RegisterIntent.ToggleAgreement -> {
                _uiState.update { it.copy(agreedToTerms = !it.agreedToTerms) }
            }

            is RegisterIntent.Submit -> {
                submit()
            }

            is RegisterIntent.ClearError -> {
                _uiState.update { it.copy(error = null) }
            }

            RegisterIntent.ConfirmAccountSwitch -> {
                confirmAccountSwitch(clearLocalData = true)
            }

            RegisterIntent.KeepLocalDataAndLogin -> {
                confirmAccountSwitch(clearLocalData = false)
            }

            RegisterIntent.CancelAccountSwitch -> {
                cancelAccountSwitch()
            }
        }
    }

    private fun updatePasswordStrength(password: String) {
        var score = 0
        if (password.length >= AccountRules.PASSWORD_MIN_LENGTH) score++
        if (password.length >= 10) score++
        if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) score++
        if (password.any { it.isDigit() }) score++
        if (password.any { !it.isLetterOrDigit() }) score++

        val strength =
            when {
                score <= 1 -> PasswordStrength.WEAK
                score <= 2 -> PasswordStrength.FAIR
                score <= 3 -> PasswordStrength.MEDIUM
                else -> PasswordStrength.STRONG
            }
        _uiState.update { it.copy(passwordStrength = strength) }
    }

    private fun submit() {
        val state = _uiState.value
        if (state.isLoading || state.accountSwitch != null || state.accountSwitchInProgress || state.registerSuccess) {
            return
        }
        if (state.nickname.isBlank() || state.email.isBlank() || state.password.isBlank()) {
            _uiState.update { it.copy(error = RegisterError.EmptyFields) }
            return
        }
        if (!AccountRules.isValidRegistrationUsername(state.nickname)) {
            _uiState.update { it.copy(error = RegisterError.UsernameInvalid) }
            return
        }
        if (state.password != state.confirmPassword) {
            _uiState.update { it.copy(error = RegisterError.PasswordMismatch) }
            return
        }
        if (state.password.length < AccountRules.PASSWORD_MIN_LENGTH) {
            _uiState.update { it.copy(error = RegisterError.PasswordTooShort) }
            return
        }
        if (state.password.length > AccountRules.PASSWORD_MAX_LENGTH) {
            _uiState.update { it.copy(error = RegisterError.PasswordTooLong) }
            return
        }
        if (!state.agreedToTerms) {
            _uiState.update { it.copy(error = RegisterError.AgreementRequired) }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    accountSwitch = null,
                    accountSwitchInProgress = false,
                    accountSwitchFailure = null,
                )
            }
            val result =
                try {
                    authRepository.register(state.nickname, state.email, state.password)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = RegisterError.Failed(Failure.Transport.Unknown(e)),
                        )
                    }
                    return@launch
                }
            when (result) {
                AuthActionResult.Success -> {
                    _uiState.update {
                        it.copy(isLoading = false, registerSuccess = true, error = null)
                    }
                }

                is AuthActionResult.AccountSwitchRequired -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            accountSwitch =
                                AccountSwitchPrompt(
                                    userId = result.userId,
                                    username = result.username,
                                    unownedLocalData = result.unownedLocalData,
                                ),
                            error = null,
                        )
                    }
                }

                AuthActionResult.SessionExpired -> {
                    _uiState.update {
                        it.copy(isLoading = false, error = RegisterError.SessionExpired)
                    }
                }

                is AuthActionResult.Failed -> {
                    _uiState.update {
                        it.copy(isLoading = false, error = result.failure.toRegisterError())
                    }
                }
            }
        }
    }

    private fun confirmAccountSwitch(clearLocalData: Boolean) {
        val state = _uiState.value
        if (state.accountSwitch == null || state.accountSwitchInProgress) return
        _uiState.update {
            it.copy(accountSwitchInProgress = true, accountSwitchFailure = null)
        }
        viewModelScope.launch {
            val result =
                try {
                    authRepository.confirmAccountSwitch(clearLocalData)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            accountSwitchFailure = Failure.Transport.Unknown(e),
                            accountSwitchInProgress = false,
                        )
                    }
                    return@launch
                }
            when (result) {
                AccountSwitchResult.Confirmed -> {
                    _uiState.update {
                        it.copy(
                            accountSwitch = null,
                            accountSwitchFailure = null,
                            accountSwitchInProgress = false,
                            registerSuccess = true,
                            error = null,
                        )
                    }
                }

                AccountSwitchResult.SessionExpired -> {
                    _uiState.update {
                        it.copy(
                            accountSwitch = null,
                            accountSwitchFailure = null,
                            accountSwitchInProgress = false,
                            error = RegisterError.SessionExpired,
                        )
                    }
                }

                is AccountSwitchResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            accountSwitchFailure = result.failure,
                            accountSwitchInProgress = false,
                        )
                    }
                }
            }
        }
    }

    private fun cancelAccountSwitch() {
        val state = _uiState.value
        if (state.accountSwitch == null || state.accountSwitchInProgress) return
        _uiState.update { it.copy(accountSwitchInProgress = true, accountSwitchFailure = null) }
        viewModelScope.launch {
            try {
                authRepository.cancelAccountSwitch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        accountSwitchFailure = Failure.Transport.Unknown(e),
                        accountSwitchInProgress = false,
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    accountSwitch = null,
                    accountSwitchFailure = null,
                    accountSwitchInProgress = false,
                )
            }
        }
    }
}

data class RegisterUiState(
    val nickname: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isPasswordVisible: Boolean = false,
    val agreedToTerms: Boolean = false,
    val passwordStrength: PasswordStrength = PasswordStrength.WEAK,
    val isLoading: Boolean = false,
    val error: RegisterError? = null,
    val registerSuccess: Boolean = false,
    val accountSwitch: AccountSwitchPrompt? = null,
    val accountSwitchInProgress: Boolean = false,
    val accountSwitchFailure: Failure? = null,
) {
    val passwordMismatch: Boolean
        get() = confirmPassword.isNotEmpty() && password != confirmPassword
}

enum class PasswordStrength(val level: Int) {
    WEAK(1),
    FAIR(2),
    MEDIUM(3),
    STRONG(4),
}

sealed interface RegisterError {
    data object EmptyFields : RegisterError

    data object UsernameInvalid : RegisterError

    data object PasswordMismatch : RegisterError

    data object PasswordTooShort : RegisterError

    data object PasswordTooLong : RegisterError

    data object AgreementRequired : RegisterError

    data object Conflict : RegisterError

    data object SessionExpired : RegisterError

    data class Failed(val failure: Failure) : RegisterError
}

internal fun Failure.toRegisterError(): RegisterError =
    if (this is Failure.Http && status == HttpStatusCode.Conflict) {
        RegisterError.Conflict
    } else {
        RegisterError.Failed(this)
    }
