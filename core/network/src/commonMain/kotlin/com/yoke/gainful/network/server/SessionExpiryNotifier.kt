package com.yoke.gainful.network.server

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Bridges deterministic refresh-token failures detected by the network layer to the auth
 * state machine, so any authenticated call that fails to renew the session enters Expired.
 */
class SessionExpiryNotifier {
    private val handler = MutableStateFlow<suspend (String?) -> Unit>({})

    fun register(handler: suspend (failedRefreshToken: String?) -> Unit) {
        this.handler.value = handler
    }

    suspend fun notifyExpired(failedRefreshToken: String? = null) {
        handler.value.invoke(failedRefreshToken)
    }
}
