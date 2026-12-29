package com.yoke.gainful.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PushConnectionState {
    data object Disconnected : PushConnectionState

    data object Unsupported : PushConnectionState

    data class Connected(
        val heartbeatSupported: Boolean,
    ) : PushConnectionState
}

class PushConnectionStateHolder {
    private val _state = MutableStateFlow<PushConnectionState>(PushConnectionState.Disconnected)
    val state: StateFlow<PushConnectionState> = _state.asStateFlow()

    fun set(state: PushConnectionState) {
        _state.value = state
    }
}
