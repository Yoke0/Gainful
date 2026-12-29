package com.yoke.gainful.feature.account.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AccountSecurityViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AccountSecurityUiState())
    val uiState: StateFlow<AccountSecurityUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<AccountSecurityEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()
    private var sessionsLoadGeneration = 0L

    init {
        viewModelScope.launch {
            authRepository.authState.collect { authState ->
                _uiState.update { state ->
                    when (authState) {
                        is AuthState.Authenticated -> {
                            state.copy(
                                isLoggedIn = true,
                                profile = authState.profile,
                            )
                        }

                        is AuthState.LoggedOut, is AuthState.Expired -> {
                            state.copy(
                                isLoggedIn = false,
                                profile = null,
                                sessions = emptyList(),
                                sessionsLoading = false,
                                sessionsError = null,
                                sessionsErrorId = 0L,
                                revokingSessionIds = emptySet(),
                            )
                        }
                    }
                }
                if (authState !is AuthState.Authenticated) {
                    sessionsLoadGeneration++
                }
            }
        }
    }

    fun onIntent(intent: AccountSecurityIntent) {
        when (intent) {
            AccountSecurityIntent.Refresh -> {
                refresh()
            }

            AccountSecurityIntent.RefreshSessions -> {
                viewModelScope.launch { loadSessions() }
            }

            is AccountSecurityIntent.RevokeSession -> {
                revokeSession(intent.sessionId)
            }
        }
    }

    private fun refresh() {
        viewModelScope.launch { authRepository.refreshProfileIfStale() }
        viewModelScope.launch { loadSessions() }
    }

    private suspend fun loadSessions() {
        if (!_uiState.value.isLoggedIn) return
        val generation = ++sessionsLoadGeneration
        _uiState.update { it.copy(sessionsLoading = true, sessionsError = null) }
        val result = authRepository.getSessions()
        if (generation != sessionsLoadGeneration) return
        result.fold(
            onSuccess = { sessions ->
                _uiState.update {
                    it.copy(
                        sessionsLoading = false,
                        sessions = sessions,
                        sessionsError = null,
                        sessionsErrorId = 0L,
                    )
                }
            },
            onFailure = { failure ->
                _uiState.update {
                    it.copy(
                        sessionsLoading = false,
                        sessionsError =
                            failure as? Failure ?: Failure.Transport.Unknown(failure),
                        sessionsErrorId = it.sessionsErrorId + 1,
                    )
                }
            },
        )
    }

    private fun revokeSession(sessionId: String) {
        val state = _uiState.value
        if (sessionId in state.revokingSessionIds) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    revokingSessionIds = it.revokingSessionIds + sessionId,
                    sessionsError = null,
                )
            }
            val result = authRepository.revokeSession(sessionId)
            if (authRepository.authState.value !is AuthState.Authenticated) return@launch
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            revokingSessionIds = it.revokingSessionIds - sessionId,
                            sessions = it.sessions.filterNot { session -> session.id == sessionId },
                        )
                    }
                    _events.tryEmit(AccountSecurityEvent.SessionRevoked)
                    loadSessions()
                },
                onFailure = { failure ->
                    _uiState.update {
                        it.copy(
                            revokingSessionIds = it.revokingSessionIds - sessionId,
                            sessionsError =
                                failure as? Failure ?: Failure.Transport.Unknown(failure),
                            sessionsErrorId = it.sessionsErrorId + 1,
                        )
                    }
                },
            )
        }
    }
}

data class AccountSecurityUiState(
    val isLoggedIn: Boolean = false,
    val profile: UserProfile? = null,
    val sessions: List<UserSession> = emptyList(),
    val sessionsLoading: Boolean = false,
    val sessionsError: Failure? = null,
    val sessionsErrorId: Long = 0L,
    val revokingSessionIds: Set<String> = emptySet(),
)

sealed interface AccountSecurityIntent {
    data object Refresh : AccountSecurityIntent

    data object RefreshSessions : AccountSecurityIntent

    data class RevokeSession(val sessionId: String) : AccountSecurityIntent
}

enum class AccountSecurityEvent {
    SessionRevoked,
}
