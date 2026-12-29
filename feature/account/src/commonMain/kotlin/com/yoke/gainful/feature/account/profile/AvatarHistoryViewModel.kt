package com.yoke.gainful.feature.account.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.model.AvatarHistoryEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

sealed interface AvatarHistoryIntent {
    data object Open : AvatarHistoryIntent

    data object Dismiss : AvatarHistoryIntent

    data object Retry : AvatarHistoryIntent

    data class Restore(val fileId: String) : AvatarHistoryIntent
}

sealed interface AvatarHistoryEvent {
    data object Restored : AvatarHistoryEvent

    data class RestoreFailed(val failure: Failure) : AvatarHistoryEvent
}

data class AvatarHistoryUiState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val loadFailure: Failure? = null,
    val currentAvatarUrl: String? = null,
    val currentEntry: AvatarHistoryEntry? = null,
    val history: List<AvatarHistoryEntry> = emptyList(),
    val restoringFileId: String? = null,
)

class AvatarHistoryViewModel(
    private val authRepository: AuthRepository,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : ViewModel() {
    private val _uiState = MutableStateFlow(AvatarHistoryUiState())
    val uiState = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<AvatarHistoryEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    private var loadJob: Job? = null
    private var restoreJob: Job? = null

    init {
        viewModelScope.launch {
            authRepository.authState.collect { authState ->
                if (authState !is AuthState.Authenticated) {
                    loadJob?.cancel()
                    restoreJob?.cancel()
                    _uiState.value = AvatarHistoryUiState()
                }
            }
        }
        viewModelScope.launch {
            authRepository.authState
                .map { (it as? AuthState.Authenticated)?.profile?.avatarUrl }
                .distinctUntilChanged()
                .collect { avatarUrl ->
                    val state = _uiState.value
                    if (
                        state.isOpen &&
                        !state.isLoading &&
                        state.restoringFileId == null &&
                        avatarUrl != null &&
                        avatarUrl != state.currentAvatarUrl
                    ) {
                        load()
                    }
                }
        }
    }

    fun onIntent(intent: AvatarHistoryIntent) {
        when (intent) {
            AvatarHistoryIntent.Open -> open()
            AvatarHistoryIntent.Dismiss -> dismiss()
            AvatarHistoryIntent.Retry -> retry()
            is AvatarHistoryIntent.Restore -> restore(intent.fileId)
        }
    }

    private fun open() {
        if (_uiState.value.isOpen) return
        _uiState.update { it.copy(isOpen = true) }
        load()
    }

    private fun retry() {
        if (!_uiState.value.isOpen) return
        load()
    }

    private fun dismiss() {
        if (_uiState.value.restoringFileId != null) return
        loadJob?.cancel()
        _uiState.value = AvatarHistoryUiState()
    }

    private fun load() {
        loadJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = true,
                loadFailure = null,
                currentAvatarUrl = null,
                currentEntry = null,
                history = emptyList(),
                restoringFileId = null,
            )
        }
        loadJob =
            viewModelScope.launch {
                try {
                    authRepository.getAvatarHistory().fold(
                        onSuccess = { history ->
                            if (!_uiState.value.isOpen) return@launch
                            val currentEntry = history.items.firstOrNull { it.isCurrent }
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    loadFailure = null,
                                    currentAvatarUrl = history.currentAvatarUrl ?: currentEntry?.avatarUrl,
                                    currentEntry = currentEntry,
                                    history =
                                        history.items
                                            .filterNot { item -> item.isCurrent }
                                            .sortedByDescending { item -> item.lastUsedAt },
                                )
                            }
                        },
                        onFailure = { failure ->
                            if (!_uiState.value.isOpen) return@launch
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    loadFailure = failure as? Failure ?: Failure.Transport.Unknown(failure),
                                )
                            }
                        },
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!_uiState.value.isOpen) return@launch
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadFailure = Failure.Transport.Unknown(e),
                        )
                    }
                }
            }
    }

    private fun restore(fileId: String) {
        val state = _uiState.value
        if (!state.isOpen || state.isLoading || state.restoringFileId != null) return
        val target = state.history.firstOrNull { it.fileId == fileId } ?: return
        _uiState.update { it.copy(restoringFileId = fileId) }
        restoreJob =
            viewModelScope.launch {
                try {
                    val _ =
                        authRepository.restoreAvatar(fileId).fold(
                            onSuccess = {
                                if (!_uiState.value.isOpen) return@launch
                                val currentState = _uiState.value
                                val previous = currentState.currentEntry
                                val nextLastUsedAt =
                                    maxOf(
                                        nowMillis(),
                                        (currentState.history.maxOfOrNull { it.lastUsedAt } ?: 0L) + 1L,
                                    )
                                val nextHistory =
                                    buildList {
                                        if (previous != null) {
                                            add(previous.copy(isCurrent = false, lastUsedAt = nextLastUsedAt))
                                        }
                                        addAll(currentState.history.filterNot { it.fileId == fileId })
                                    }.sortedByDescending { it.lastUsedAt }
                                _uiState.update {
                                    it.copy(
                                        currentAvatarUrl = target.avatarUrl,
                                        currentEntry = target.copy(isCurrent = true, lastUsedAt = nextLastUsedAt),
                                        history = nextHistory,
                                        restoringFileId = null,
                                    )
                                }
                                _events.tryEmit(AvatarHistoryEvent.Restored)
                            },
                            onFailure = { failure ->
                                if (!_uiState.value.isOpen) return@launch
                                _uiState.update { it.copy(restoringFileId = null) }
                                _events.tryEmit(
                                    AvatarHistoryEvent.RestoreFailed(
                                        failure as? Failure ?: Failure.Transport.Unknown(failure),
                                    ),
                                )
                            },
                        )
                } catch (e: CancellationException) {
                    _uiState.update { it.copy(restoringFileId = null) }
                    throw e
                } catch (e: Exception) {
                    if (!_uiState.value.isOpen) return@launch
                    _uiState.update { it.copy(restoringFileId = null) }
                    _events.tryEmit(AvatarHistoryEvent.RestoreFailed(Failure.Transport.Unknown(e)))
                }
            }
    }
}
