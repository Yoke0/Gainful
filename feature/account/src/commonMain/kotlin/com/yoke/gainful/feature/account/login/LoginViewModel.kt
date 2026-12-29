package com.yoke.gainful.feature.account.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.account.AccountSessionManager
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.AccountSwitchResult
import com.yoke.gainful.data.repository.AuthActionResult
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.feature.account.components.AccountSwitchPrompt
import com.yoke.gainful.model.RecentAccount
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(
    private val authRepository: AuthRepository,
    private val accountSessionManager: AccountSessionManager? = null,
) : ViewModel() {
    private val _uiState =
        MutableStateFlow(
            LoginUiState(recentAccounts = authRepository.recentAccounts.value),
        )
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()
    private var shownSessionExpiredEventId: Long? = null

    init {
        viewModelScope.launch {
            authRepository.recentAccounts.collect { accounts ->
                _uiState.update { it.copy(recentAccounts = accounts) }
            }
        }
    }

    fun showSessionExpired(eventId: Long = 0L) {
        if (shownSessionExpiredEventId == eventId) return
        shownSessionExpiredEventId = eventId
        _uiState.update { it.copy(error = LoginError.SessionExpired) }
    }

    fun onIntent(intent: LoginIntent) {
        when (intent) {
            is LoginIntent.SetIdentifier -> {
                _uiState.update { state ->
                    if (state.identifier == intent.value) {
                        state
                    } else {
                        state.copy(identifier = intent.value, error = null)
                    }
                }
            }

            is LoginIntent.SetPassword -> {
                _uiState.update { state ->
                    if (state.password == intent.value) {
                        state
                    } else {
                        state.copy(password = intent.value, error = null)
                    }
                }
            }

            is LoginIntent.SetInitialIdentifier -> {
                _uiState.update { state ->
                    if (intent.value.isBlank() || state.identifier.isNotBlank()) {
                        state
                    } else {
                        state.copy(identifier = intent.value)
                    }
                }
            }

            is LoginIntent.SelectAccount -> {
                _uiState.update { state ->
                    val sameAccount = state.identifier.trim().equals(intent.username, ignoreCase = true)
                    state.copy(
                        identifier = intent.username,
                        password = if (sameAccount) state.password else "",
                        isPasswordVisible = if (sameAccount) state.isPasswordVisible else false,
                        error = null,
                    )
                }
            }

            LoginIntent.SelectNewAccount -> {
                _uiState.update {
                    it.copy(
                        identifier = "",
                        password = "",
                        isPasswordVisible = false,
                        error = null,
                    )
                }
            }

            LoginIntent.ClearIdentifier -> {
                _uiState.update { it.copy(identifier = "", error = null) }
            }

            is LoginIntent.TogglePasswordVisibility -> {
                _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
            }

            is LoginIntent.Submit -> {
                submit()
            }

            is LoginIntent.ClearError -> {
                _uiState.update { it.copy(error = null) }
            }

            LoginIntent.ConfirmAccountSwitch -> {
                confirmAccountSwitch(clearLocalData = true)
            }

            LoginIntent.KeepLocalDataAndLogin -> {
                confirmAccountSwitch(clearLocalData = false)
            }

            LoginIntent.CancelAccountSwitch -> {
                cancelAccountSwitch()
            }
        }
    }

    private fun submit() {
        val state = _uiState.value
        if (state.isLoading || state.accountSwitch != null || state.accountSwitchInProgress || state.loginSuccess) {
            return
        }
        if (state.identifier.isBlank() || state.password.isBlank()) {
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
                    loginAction(state.identifier, state.password)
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

    private suspend fun loginAction(
        identifier: String,
        password: String,
    ): AuthActionResult {
        val manager = accountSessionManager ?: return authRepository.login(identifier, password)
        return when (val result = manager.enterAccount(identifier, password)) {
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
    val identifier: String = "",
    val password: String = "",
    val recentAccounts: List<RecentAccount> = emptyList(),
    val isPasswordVisible: Boolean = false,
    val isLoading: Boolean = false,
    val error: LoginError? = null,
    val loginSuccess: Boolean = false,
    val accountSwitch: AccountSwitchPrompt? = null,
    val accountSwitchInProgress: Boolean = false,
    val accountSwitchFailure: Failure? = null,
) {
    val selectedAccount: String?
        get() =
            recentAccounts
                .firstOrNull { it.username.equals(identifier.trim(), ignoreCase = true) }
                ?.username

    val invalidFields: Set<LoginField>
        get() =
            when (error) {
                LoginError.EmptyFields -> {
                    buildSet {
                        if (identifier.isBlank()) add(LoginField.Identifier)
                        if (password.isBlank()) add(LoginField.Password)
                    }
                }

                LoginError.InvalidCredentials -> {
                    setOf(LoginField.Identifier, LoginField.Password)
                }

                else -> {
                    emptySet()
                }
            }
}

enum class LoginField {
    Identifier,
    Password,
}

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
