package com.yoke.gainful.network.server

import com.yoke.gainful.api.push.v1.ServerMessage

interface PushClient {
    suspend fun connect(
        onConnected: suspend () -> Unit = {},
        onMessage: suspend (ServerMessage) -> Unit,
    ): PushConnectOutcome
}

sealed interface PushConnectOutcome {
    data class Closed(
        val code: Int?,
        val reason: String?,
    ) : PushConnectOutcome

    data object Unauthorized : PushConnectOutcome

    data object Unsupported : PushConnectOutcome

    data object NoSession : PushConnectOutcome

    data class Failed(
        val cause: Throwable,
    ) : PushConnectOutcome
}
