package com.yoke.gainful.feature.account.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.account.AccountSessionController
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.LocalAccountRepository
import com.yoke.gainful.feature.account.credential.CredentialError
import com.yoke.gainful.feature.account.credential.CredentialOutcome
import com.yoke.gainful.feature.account.credential.verifyCredentials
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
import com.yoke.gainful.feature.account.validation.AccountFormValidation
import com.yoke.gainful.model.LocalAccount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(
    private val authRepository: AuthRepository,
    private val accountSessionController: AccountSessionController,
    private val localAccountRepository: LocalAccountRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()
    private var shownSessionExpiredEventId: Long? = null

    init {
        viewModelScope.launch {
            localAccountRepository.accounts.collect { accounts ->
                _uiState.update { it.copy(savedAccounts = accounts) }
            }
        }
    }

    fun showSessionExpired(eventId: Long = 0L) {
        if (shownSessionExpiredEventId == eventId) return
        shownSessionExpiredEventId = eventId
        _uiState.update { it.copy(error = LoginError.Credential(CredentialError.SessionExpired)) }
    }

    fun onIntent(intent: LoginIntent) {
        when (intent) {
            is LoginIntent.SetIdentifier -> {
                _uiState.update { state ->
                    if (state.identifier == intent.value) {
                        state
                    } else {
                        state.copy(
                            identifier = intent.value,
                            error = null,
                            touchedFields = state.touchedFields + AccountField.Identifier,
                        )
                    }
                }
            }

            is LoginIntent.SetPassword -> {
                _uiState.update { state ->
                    if (state.password == intent.value) {
                        state
                    } else {
                        state.copy(
                            password = intent.value,
                            error = null,
                            touchedFields = state.touchedFields + AccountField.Password,
                        )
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
                        touchedFields = emptySet(),
                        validationAttempt = 0,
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
                        touchedFields = emptySet(),
                        validationAttempt = 0,
                    )
                }
            }

            LoginIntent.ClearIdentifier -> {
                _uiState.update { state ->
                    if (state.identifier.isEmpty()) {
                        state
                    } else {
                        state.copy(
                            identifier = "",
                            error = null,
                            touchedFields = state.touchedFields + AccountField.Identifier,
                        )
                    }
                }
            }

            is LoginIntent.TogglePasswordVisibility -> {
                _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
            }

            is LoginIntent.Submit -> {
                submit()
            }

            is LoginIntent.MarkFieldTouched -> {
                _uiState.update { state ->
                    if (intent.field !in LoginFields || intent.field in state.touchedFields) {
                        state
                    } else {
                        state.copy(touchedFields = state.touchedFields + intent.field)
                    }
                }
            }

            is LoginIntent.ClearError -> {
                _uiState.update { it.copy(error = null) }
            }
        }
    }

    private fun submit() {
        val state = _uiState.value
        if (state.isLoading || state.loginSuccess) {
            return
        }
        if (state.fieldErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    touchedFields = it.touchedFields + LoginFields,
                    validationAttempt = it.validationAttempt + 1,
                    error = null,
                )
            }
            return
        }
        if (isCurrentAccount(state.identifier)) {
            _uiState.update { it.copy(error = LoginError.AlreadySignedIn) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val outcome =
                try {
                    accountSessionController.verifyCredentials(state.identifier, state.password)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    CredentialOutcome.Failed(CredentialError.Failed(Failure.Transport.Unknown(e)))
                }
            when (outcome) {
                CredentialOutcome.Success -> {
                    _uiState.update {
                        it.copy(isLoading = false, loginSuccess = true, error = null)
                    }
                }

                CredentialOutcome.SessionExpired -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = LoginError.Credential(CredentialError.SessionExpired),
                        )
                    }
                }

                is CredentialOutcome.Failed -> {
                    _uiState.update {
                        it.copy(isLoading = false, error = LoginError.Credential(outcome.error))
                    }
                }
            }
        }
    }

    private fun isCurrentAccount(identifier: String): Boolean {
        val profile =
            (authRepository.authState.value as? AuthState.Authenticated)?.profile
                ?: return false
        val normalizedIdentifier = AccountRules.normalizeUsername(identifier)
        return normalizedIdentifier == AccountRules.normalizeUsername(profile.username) ||
            (
                profile.email.isNotBlank() &&
                    normalizedIdentifier == AccountRules.normalizeEmail(profile.email)
            )
    }
}

data class LoginUiState(
    val identifier: String = "",
    val password: String = "",
    val savedAccounts: List<LocalAccount> = emptyList(),
    val isPasswordVisible: Boolean = false,
    val isLoading: Boolean = false,
    val error: LoginError? = null,
    val loginSuccess: Boolean = false,
    val touchedFields: Set<AccountField> = emptySet(),
    val validationAttempt: Int = 0,
) {
    val selectedAccount: String?
        get() =
            savedAccounts
                .firstOrNull { it.username.equals(identifier.trim(), ignoreCase = true) }
                ?.username

    val fieldErrors: Map<AccountField, AccountFieldError>
        get() =
            buildMap {
                AccountFormValidation.loginIdentifier(identifier)?.let {
                    put(AccountField.Identifier, it)
                }
                AccountFormValidation.loginPassword(password)?.let {
                    put(AccountField.Password, it)
                }
            }

    val visibleFieldErrors: Map<AccountField, AccountFieldError>
        get() = fieldErrors.filterKeys { it in touchedFields }
}

sealed interface LoginError {
    data object AlreadySignedIn : LoginError

    data class Credential(val error: CredentialError) : LoginError
}

private val LoginFields = setOf(AccountField.Identifier, AccountField.Password)
