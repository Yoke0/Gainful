package com.yoke.gainful.feature.account.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

class LoginViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()
    private var shownSessionExpiredEventId: Long? = null

    fun showSessionExpired(eventId: Long = 0L) {
        if (shownSessionExpiredEventId == eventId) return
        shownSessionExpiredEventId = eventId
        _uiState.update { it.copy(error = LoginError.SessionExpired) }
    }

    fun onIntent(intent: LoginIntent) {
        when (intent) {
            is LoginIntent.SetUsername -> _uiState.update { it.copy(username = intent.value) }
            is LoginIntent.SetPassword -> _uiState.update { it.copy(password = intent.value) }
            is LoginIntent.TogglePasswordVisibility -> _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
            is LoginIntent.Submit -> submit()
            is LoginIntent.ClearError -> _uiState.update { it.copy(error = null) }
            LoginIntent.ConfirmAccountSwitch -> confirmAccountSwitch(clearLocalData = true)
            LoginIntent.KeepLocalDataAndLogin -> confirmAccountSwitch(clearLocalData = false)
            LoginIntent.CancelAccountSwitch -> cancelAccountSwitch()
        }
    }

    private fun submit() {
        val state = _uiState.value
        if (state.isLoading || state.accountSwitch != null || state.accountSwitchInProgress || state.loginSuccess) {
            return
        }
        if (state.username.isBlank() || state.password.isBlank()) {
            _uiState.update { it.copy(error = LoginError.EmptyFields) }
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
                    authRepository.login(state.username, state.password)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = LoginError.Failed(Failure.Transport.Unknown(e)),
                        )
                    }
                    return@launch
                }
            when (result) {
                AuthActionResult.Success -> {
                    _uiState.update {
                        it.copy(isLoading = false, loginSuccess = true, error = null)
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
                        it.copy(isLoading = false, error = LoginError.SessionExpired)
                    }
                }

                is AuthActionResult.Failed -> {
                    _uiState.update {
                        it.copy(isLoading = false, error = result.failure.toLoginError())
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
                            loginSuccess = true,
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
                            error = LoginError.SessionExpired,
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

data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isLoading: Boolean = false,
    val error: LoginError? = null,
    val loginSuccess: Boolean = false,
    val accountSwitch: AccountSwitchPrompt? = null,
    val accountSwitchInProgress: Boolean = false,
    val accountSwitchFailure: Failure? = null,
)

sealed interface LoginError {
    data object EmptyFields : LoginError

    data object InvalidCredentials : LoginError

    data object SessionExpired : LoginError

    data class Failed(val failure: Failure) : LoginError
}

internal fun Failure.toLoginError(): LoginError =
    if (this is Failure.Http && status == HttpStatusCode.Unauthorized) {
        LoginError.InvalidCredentials
    } else {
        LoginError.Failed(this)
    }
