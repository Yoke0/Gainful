package com.yoke.gainful.feature.account.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.AccountRules
import com.yoke.gainful.api.Failure
import com.yoke.gainful.data.account.AccountSessionManager
import com.yoke.gainful.data.repository.AccountSessionResult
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
    private val accountSessionManager: AccountSessionManager? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    fun onIntent(intent: RegisterIntent) {
        when (intent) {
            is RegisterIntent.SetUsername -> {
                _uiState.update { state ->
                    if (state.username == intent.value) {
                        state
                    } else {
                        state.copy(username = intent.value, error = null)
                    }
                }
            }

            is RegisterIntent.SetEmail -> {
                _uiState.update { state ->
                    if (state.email == intent.value) {
                        state
                    } else {
                        state.copy(email = intent.value, error = null)
                    }
                }
            }

            is RegisterIntent.SetPassword -> {
                val changed = _uiState.value.password != intent.value
                _uiState.update { state ->
                    if (state.password == intent.value) {
                        state
                    } else {
                        state.copy(password = intent.value, error = null)
                    }
                }
                if (changed) {
                    updatePasswordStrength(intent.value)
                }
            }

            is RegisterIntent.SetConfirmPassword -> {
                _uiState.update { state ->
                    if (state.confirmPassword == intent.value) {
                        state
                    } else {
                        state.copy(confirmPassword = intent.value, error = null)
                    }
                }
            }

            is RegisterIntent.TogglePasswordVisibility -> {
                _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
            }

            is RegisterIntent.ToggleAgreement -> {
                _uiState.update { it.copy(agreedToTerms = !it.agreedToTerms, error = null) }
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
        if (
            state.username.isBlank() ||
            state.email.isBlank() ||
            state.password.isBlank() ||
            state.confirmPassword.isBlank()
        ) {
            _uiState.update { it.copy(error = RegisterError.EmptyFields) }
            return
        }
        if (!AccountRules.isValidRegistrationUsername(state.username)) {
            _uiState.update { it.copy(error = RegisterError.UsernameInvalid) }
            return
        }
        if (!AccountRules.isValidEmail(state.email)) {
            _uiState.update { it.copy(error = RegisterError.EmailInvalid) }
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
        if (state.password != state.confirmPassword) {
            _uiState.update { it.copy(error = RegisterError.PasswordMismatch) }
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
                    registerAction(state.username, state.email, state.password)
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

    private suspend fun registerAction(
        username: String,
        email: String,
        password: String,
    ): AuthActionResult {
        val manager = accountSessionManager ?: return authRepository.register(username, email, password)
        return when (val result = manager.register(username, email, password)) {
            is AccountSessionResult.Success -> AuthActionResult.Success
            AccountSessionResult.SessionExpired -> AuthActionResult.SessionExpired
            is AccountSessionResult.Failed -> AuthActionResult.Failed(result.failure)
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
    val username: String = "",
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
)

enum class PasswordStrength(val level: Int) {
    WEAK(1),
    FAIR(2),
    MEDIUM(3),
    STRONG(4),
}

sealed interface RegisterError {
    data object EmptyFields : RegisterError

    data object UsernameInvalid : RegisterError

    data object EmailInvalid : RegisterError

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
