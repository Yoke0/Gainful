package com.yoke.gainful.feature.account.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.AccountRules
import com.yoke.gainful.api.Failure
import com.yoke.gainful.data.account.AccountSessionManager
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val authRepository: AuthRepository,
    private val accountSessionManager: AccountSessionManager? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ProfileEvent>(extraBufferCapacity = 1)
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
                                nicknameEditing = false,
                                nicknameDraft = "",
                                nicknameSaving = false,
                                nicknameError = null,
                                sessions = emptyList(),
                                sessionsLoading = false,
                                sessionsError = null,
                                sessionsErrorId = 0L,
                                revokingSessionIds = emptySet(),
                                showLogoutConfirm = false,
                                logoutInProgress = false,
                                logoutError = false,
                            )
                        }
                    }
                }
                if (authState !is AuthState.Authenticated) {
                    sessionsLoadGeneration++
                }
            }
        }
        viewModelScope.launch {
            val initialState = authRepository.authState.value
            if (initialState is AuthState.Authenticated) {
                _uiState.update {
                    it.copy(
                        isLoggedIn = true,
                        profile = initialState.profile,
                    )
                }
                viewModelScope.launch { authRepository.refreshProfile() }
                viewModelScope.launch { loadSessions() }
            }
        }
    }

    fun onIntent(intent: ProfileIntent) {
        when (intent) {
            ProfileIntent.StartNicknameEdit -> startNicknameEdit()
            ProfileIntent.CancelNicknameEdit -> cancelNicknameEdit()
            is ProfileIntent.SetNicknameDraft -> setNicknameDraft(intent.value)
            ProfileIntent.SaveNickname -> saveNickname()
            ProfileIntent.RefreshSessions -> refreshSessions()
            is ProfileIntent.RevokeSession -> revokeSession(intent.sessionId)
            ProfileIntent.RequestLogout -> requestLogout()
            ProfileIntent.DismissLogout -> dismissLogout()
            ProfileIntent.ConfirmLogout -> confirmLogout()
        }
    }

    private fun requestLogout() {
        if (_uiState.value.logoutInProgress) return
        _uiState.update { it.copy(showLogoutConfirm = true, logoutError = false) }
    }

    private fun dismissLogout() {
        if (_uiState.value.logoutInProgress) return
        _uiState.update { it.copy(showLogoutConfirm = false, logoutError = false) }
    }

    private fun confirmLogout() {
        val manager = accountSessionManager ?: return
        if (_uiState.value.logoutInProgress) return
        _uiState.update { it.copy(logoutInProgress = true, logoutError = false) }
        viewModelScope.launch {
            try {
                manager.logout()
                _uiState.update {
                    it.copy(
                        showLogoutConfirm = false,
                        logoutInProgress = false,
                        logoutError = false,
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(logoutInProgress = false) }
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        logoutInProgress = false,
                        logoutError = true,
                    )
                }
            }
        }
    }

    private fun startNicknameEdit() {
        val state = _uiState.value
        if (state.profile == null || state.nicknameSaving) return
        _uiState.update {
            it.copy(
                nicknameEditing = true,
                nicknameDraft = it.profile?.displayName.orEmpty(),
                nicknameError = null,
            )
        }
    }

    private fun cancelNicknameEdit() {
        if (_uiState.value.nicknameSaving) return
        _uiState.update {
            it.copy(
                nicknameEditing = false,
                nicknameDraft = "",
                nicknameError = null,
            )
        }
    }

    private fun setNicknameDraft(value: String) {
        _uiState.update {
            it.copy(
                nicknameDraft = value,
                nicknameError = validateNickname(value),
            )
        }
    }

    private fun saveNickname() {
        val state = _uiState.value
        if (state.nicknameSaving || state.profile == null) return
        val normalized = AccountRules.normalizeNickname(state.nicknameDraft)
        val error = validateNickname(state.nicknameDraft)
        if (error != null) {
            _uiState.update { it.copy(nicknameError = error) }
            return
        }
        if (normalized == state.profile.displayName) {
            cancelNicknameEdit()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(nicknameSaving = true, nicknameError = null) }
            val result = authRepository.updateProfile(normalized)
            if (authRepository.authState.value !is AuthState.Authenticated) return@launch
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            nicknameSaving = false,
                            nicknameEditing = false,
                            nicknameDraft = normalized,
                            nicknameError = null,
                        )
                    }
                    _events.tryEmit(ProfileEvent.NicknameSaved)
                },
                onFailure = { failure ->
                    _uiState.update {
                        it.copy(
                            nicknameSaving = false,
                            nicknameError =
                                NicknameEditError.Failed(
                                    failure as? Failure ?: Failure.Transport.Unknown(failure),
                                ),
                        )
                    }
                },
            )
        }
    }

    private fun refreshSessions() {
        viewModelScope.launch {
            loadSessions()
        }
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
                    _events.tryEmit(ProfileEvent.SessionRevoked)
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

    private fun validateNickname(value: String): NicknameEditError? {
        val normalized = AccountRules.normalizeNickname(value)
        return when {
            normalized.isEmpty() -> NicknameEditError.Empty
            normalized.length > AccountRules.NICKNAME_MAX_LENGTH -> NicknameEditError.TooLong
            normalized.any { it.isISOControl() } -> NicknameEditError.Invalid
            else -> null
        }
    }
}

data class ProfileUiState(
    val isLoggedIn: Boolean = false,
    val profile: UserProfile? = null,
    val nicknameEditing: Boolean = false,
    val nicknameDraft: String = "",
    val nicknameSaving: Boolean = false,
    val nicknameError: NicknameEditError? = null,
    val sessions: List<UserSession> = emptyList(),
    val sessionsLoading: Boolean = false,
    val sessionsError: Failure? = null,
    val sessionsErrorId: Long = 0L,
    val revokingSessionIds: Set<String> = emptySet(),
    val showLogoutConfirm: Boolean = false,
    val logoutInProgress: Boolean = false,
    val logoutError: Boolean = false,
)

private val UserProfile.displayName: String
    get() = nickname?.takeIf { it.isNotBlank() } ?: username
