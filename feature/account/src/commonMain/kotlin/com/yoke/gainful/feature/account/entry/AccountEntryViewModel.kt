package com.yoke.gainful.feature.account.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.account.AccountSessionController
import com.yoke.gainful.data.repository.LocalAccountRepository
import com.yoke.gainful.feature.account.credential.CredentialError
import com.yoke.gainful.feature.account.credential.CredentialOutcome
import com.yoke.gainful.feature.account.credential.verifyCredentials
import com.yoke.gainful.feature.account.validation.AccountFieldError
import com.yoke.gainful.feature.account.validation.AccountFormValidation
import com.yoke.gainful.model.LocalAccount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AccountEntryViewModel(
    private val localAccountRepository: LocalAccountRepository,
    private val accountSessionController: AccountSessionController,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AccountEntryUiState())
    val uiState: StateFlow<AccountEntryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            localAccountRepository.accounts.collect { accounts ->
                _uiState.update { state ->
                    state.copy(
                        accounts = accounts,
                        selectedAccount =
                            state.selectedAccount?.let { selected ->
                                accounts.firstOrNull { it.id == selected.id }
                            },
                        removeCandidate =
                            state.removeCandidate?.let { selected ->
                                accounts.firstOrNull { it.id == selected.id }
                            },
                    )
                }
            }
        }
        viewModelScope.launch {
            accountSessionController.currentScope.collect { scope ->
                _uiState.update { it.copy(currentAccountId = scope?.accountId) }
            }
        }
    }

    fun onIntent(intent: AccountEntryIntent) {
        when (intent) {
            AccountEntryIntent.Open -> {
                _uiState.update {
                    it.copy(
                        isOpen = true,
                        currentAccountId = accountSessionController.currentScope.value?.accountId,
                        selectedAccount = null,
                        password = "",
                        isPasswordVisible = false,
                        error = null,
                        removeCandidate = null,
                        removeError = null,
                        isLoading = false,
                        removeLoading = false,
                    )
                }
            }

            AccountEntryIntent.Close -> {
                val state = _uiState.value
                if (state.isLoading || state.removeLoading) return
                _uiState.update {
                    it.copy(
                        isOpen = false,
                        selectedAccount = null,
                        password = "",
                        isPasswordVisible = false,
                        error = null,
                        removeCandidate = null,
                        removeError = null,
                    )
                }
            }

            is AccountEntryIntent.SelectAccount -> {
                if (intent.account.id == _uiState.value.currentAccountId) return
                _uiState.update {
                    it.copy(
                        selectedAccount = intent.account,
                        password = "",
                        isPasswordVisible = false,
                        error = null,
                        removeCandidate = null,
                        removeError = null,
                    )
                }
            }

            AccountEntryIntent.DismissSelection -> {
                if (_uiState.value.isLoading) return
                _uiState.update {
                    it.copy(
                        selectedAccount = null,
                        password = "",
                        isPasswordVisible = false,
                        error = null,
                    )
                }
            }

            is AccountEntryIntent.SetPassword -> {
                _uiState.update { state ->
                    if (state.password == intent.value) {
                        state
                    } else {
                        val error =
                            when (AccountFormValidation.currentPassword(intent.value)) {
                                AccountFieldError.Required -> AccountEntryError.PasswordRequired
                                AccountFieldError.PasswordTooLong -> AccountEntryError.PasswordTooLong
                                else -> null
                            }
                        state.copy(password = intent.value, error = error)
                    }
                }
            }

            AccountEntryIntent.TogglePasswordVisibility -> {
                _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
            }

            AccountEntryIntent.Submit -> {
                submit()
            }

            AccountEntryIntent.ClearError -> {
                _uiState.update { it.copy(error = null) }
            }

            is AccountEntryIntent.RequestRemove -> {
                if (_uiState.value.isLoading || _uiState.value.removeLoading) return
                _uiState.update {
                    it.copy(
                        selectedAccount = null,
                        password = "",
                        isPasswordVisible = false,
                        error = null,
                        removeCandidate = intent.account,
                        removeError = null,
                    )
                }
            }

            AccountEntryIntent.DismissRemove -> {
                if (_uiState.value.removeLoading) return
                _uiState.update {
                    it.copy(
                        removeCandidate = null,
                        removeError = null,
                    )
                }
            }

            AccountEntryIntent.SubmitRemove -> {
                submitRemove()
            }
        }
    }

    private fun submit() {
        val state = _uiState.value
        val account = state.selectedAccount ?: return
        if (state.isLoading) return
        when (AccountFormValidation.currentPassword(state.password)) {
            AccountFieldError.Required -> {
                _uiState.update { it.copy(error = AccountEntryError.PasswordRequired) }
                return
            }

            AccountFieldError.PasswordTooLong -> {
                _uiState.update { it.copy(error = AccountEntryError.PasswordTooLong) }
                return
            }

            null -> {
                Unit
            }

            else -> {
                return
            }
        }
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val outcome = accountSessionController.verifyCredentials(account.username, state.password)
                when (outcome) {
                    CredentialOutcome.Success -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                selectedAccount = null,
                                password = "",
                                error = null,
                                isOpen = false,
                            )
                        }
                    }

                    CredentialOutcome.SessionExpired -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = AccountEntryError.Credential(CredentialError.SessionExpired),
                            )
                        }
                    }

                    is CredentialOutcome.Failed -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = AccountEntryError.Credential(outcome.error),
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isLoading = false) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error =
                            AccountEntryError.Credential(
                                CredentialError.Failed(Failure.Transport.Unknown(e)),
                            ),
                    )
                }
            }
        }
    }

    private fun submitRemove() {
        val state = _uiState.value
        val account = state.removeCandidate ?: return
        if (state.removeLoading) return
        _uiState.update { it.copy(removeLoading = true, removeError = null) }
        viewModelScope.launch {
            try {
                val removed = accountSessionController.removeAccount(account.id)
                if (removed) {
                    _uiState.update {
                        it.copy(
                            removeLoading = false,
                            removeCandidate = null,
                            removeError = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            removeLoading = false,
                            removeError = AccountEntryError.RemoveFailed,
                        )
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(removeLoading = false) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        removeLoading = false,
                        removeError = AccountEntryError.Failed(Failure.Transport.Unknown(e)),
                    )
                }
            }
        }
    }
}

data class AccountEntryUiState(
    val isOpen: Boolean = false,
    val accounts: List<LocalAccount> = emptyList(),
    val currentAccountId: String? = null,
    val selectedAccount: LocalAccount? = null,
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isLoading: Boolean = false,
    val error: AccountEntryError? = null,
    val removeCandidate: LocalAccount? = null,
    val removeLoading: Boolean = false,
    val removeError: AccountEntryError? = null,
)

sealed interface AccountEntryError {
    data class Credential(val error: CredentialError) : AccountEntryError

    data object PasswordRequired : AccountEntryError

    data object PasswordTooLong : AccountEntryError

    data object RemoveFailed : AccountEntryError

    data class Failed(val failure: Failure) : AccountEntryError
}

sealed interface AccountEntryIntent {
    data object Open : AccountEntryIntent

    data object Close : AccountEntryIntent

    data class SelectAccount(val account: LocalAccount) : AccountEntryIntent

    data object DismissSelection : AccountEntryIntent

    data class SetPassword(val value: String) : AccountEntryIntent

    data object TogglePasswordVisibility : AccountEntryIntent

    data object Submit : AccountEntryIntent

    data object ClearError : AccountEntryIntent

    data class RequestRemove(val account: LocalAccount) : AccountEntryIntent

    data object DismissRemove : AccountEntryIntent

    data object SubmitRemove : AccountEntryIntent
}
