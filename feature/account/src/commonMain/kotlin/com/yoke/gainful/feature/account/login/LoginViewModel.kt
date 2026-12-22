package com.yoke.gainful.feature.account.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.Failure
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.sync.TransactionSyncService
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel internal constructor(
    private val authRepository: AuthRepository,
    private val syncTransactions: suspend () -> Unit,
) : ViewModel() {
    constructor(
        authRepository: AuthRepository,
        transactionSyncService: TransactionSyncService,
    ) : this(authRepository, { transactionSyncService.sync() })

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun showSessionExpired() {
        _uiState.update { it.copy(error = LoginError.SessionExpired) }
    }

    fun onIntent(intent: LoginIntent) {
        when (intent) {
            is LoginIntent.SetUsername -> _uiState.update { it.copy(username = intent.value) }
            is LoginIntent.SetPassword -> _uiState.update { it.copy(password = intent.value) }
            is LoginIntent.TogglePasswordVisibility -> _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
            is LoginIntent.Submit -> submit()
            is LoginIntent.ClearError -> _uiState.update { it.copy(error = null) }
        }
    }

    private fun submit() {
        val state = _uiState.value
        if (state.username.isBlank() || state.password.isBlank()) {
            _uiState.update { it.copy(error = LoginError.EmptyFields) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            authRepository.login(state.username, state.password)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false, loginSuccess = true) }
                    // Trigger transaction sync after login
                    viewModelScope.launch { syncTransactions() }
                }
                .onFailure { failure ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error =
                                (failure as? Failure)?.toLoginError()
                                    ?: LoginError.Failed(Failure.Transport.Unknown(failure)),
                        )
                    }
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
