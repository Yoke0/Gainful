package com.yoke.gainful.feature.account.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.Failure
import com.yoke.gainful.data.account.AccountSessionManager
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.LocalAccountRepository
import com.yoke.gainful.model.LocalAccount
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AccountEntryViewModel(
    private val localAccountRepository: LocalAccountRepository,
    private val accountSessionManager: AccountSessionManager,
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
    }

    fun onIntent(intent: AccountEntryIntent) {
        when (intent) {
            is AccountEntryIntent.SelectAccount -> {
                _uiState.update {
                    it.copy(
                        selectedAccount = intent.account,
                        password = "",
                        isPasswordVisible = false,
                        error = null,
                        loginSuccess = false,
                        removeCandidate = null,
                        removePassword = "",
                        removePasswordVisible = false,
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
                _uiState.update { it.copy(password = intent.value, error = null) }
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
                        removeCandidate = intent.account,
                        removePassword = "",
                        removePasswordVisible = false,
                        removeError = null,
                    )
                }
            }

            AccountEntryIntent.DismissRemove -> {
                if (_uiState.value.removeLoading) return
                _uiState.update {
                    it.copy(
                        removeCandidate = null,
                        removePassword = "",
                        removePasswordVisible = false,
                        removeError = null,
                    )
                }
            }

            is AccountEntryIntent.SetRemovePassword -> {
                _uiState.update { it.copy(removePassword = intent.value, removeError = null) }
            }

            AccountEntryIntent.ToggleRemovePasswordVisibility -> {
                _uiState.update { it.copy(removePasswordVisible = !it.removePasswordVisible) }
            }

            AccountEntryIntent.SubmitRemove -> {
                submitRemove()
            }

            AccountEntryIntent.ClearRemoveError -> {
                _uiState.update { it.copy(removeError = null) }
            }
        }
    }

    private fun submit() {
        val state = _uiState.value
        val account = state.selectedAccount ?: return
        if (state.isLoading || state.password.isBlank()) return
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val sessionResult = accountSessionManager.enterAccount(account.username, state.password)
                when (val result = sessionResult) {
                    is AccountSessionResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                password = "",
                                error = null,
                                loginSuccess = true,
                            )
                        }
                    }

                    AccountSessionResult.SessionExpired -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = Failure.Http(HttpStatusCode.Unauthorized, "Session expired"),
                            )
                        }
                    }

                    is AccountSessionResult.Failed -> {
                        _uiState.update {
                            it.copy(isLoading = false, error = result.failure)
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
                        error = Failure.Transport.Unknown(e),
                    )
                }
            }
        }
    }

    private fun submitRemove() {
        val state = _uiState.value
        val account = state.removeCandidate ?: return
        if (state.removeLoading || state.removePassword.isBlank()) return
        _uiState.update { it.copy(removeLoading = true, removeError = null) }
        viewModelScope.launch {
            try {
                val removed = accountSessionManager.removeAccount(account.id, state.removePassword)
                if (removed) {
                    _uiState.update {
                        it.copy(
                            removeLoading = false,
                            removeCandidate = null,
                            removePassword = "",
                            removeError = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            removeLoading = false,
                            removeError =
                                Failure.Http(
                                    HttpStatusCode.Unauthorized,
                                    "Invalid credentials",
                                ),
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
                        removeError = Failure.Transport.Unknown(e),
                    )
                }
            }
        }
    }
}

data class AccountEntryUiState(
    val accounts: List<LocalAccount> = emptyList(),
    val selectedAccount: LocalAccount? = null,
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isLoading: Boolean = false,
    val error: Failure? = null,
    val loginSuccess: Boolean = false,
    val removeCandidate: LocalAccount? = null,
    val removePassword: String = "",
    val removePasswordVisible: Boolean = false,
    val removeLoading: Boolean = false,
    val removeError: Failure? = null,
)

sealed interface AccountEntryIntent {
    data class SelectAccount(val account: LocalAccount) : AccountEntryIntent

    data object DismissSelection : AccountEntryIntent

    data class SetPassword(val value: String) : AccountEntryIntent

    data object TogglePasswordVisibility : AccountEntryIntent

    data object Submit : AccountEntryIntent

    data object ClearError : AccountEntryIntent

    data class RequestRemove(val account: LocalAccount) : AccountEntryIntent

    data object DismissRemove : AccountEntryIntent

    data class SetRemovePassword(val value: String) : AccountEntryIntent

    data object ToggleRemovePasswordVisibility : AccountEntryIntent

    data object SubmitRemove : AccountEntryIntent

    data object ClearRemoveError : AccountEntryIntent
}
