package com.yoke.gainful.server.sync

import com.yoke.gainful.api.push.v1.ServerMessage
import kotlin.uuid.Uuid

internal interface SyncConnection {
    val userId: Uuid
    val sessionId: Uuid

    fun send(message: ServerMessage): Boolean

    fun close(code: Int, reason: String)

    fun closeAfter(
        message: ServerMessage,
        code: Int,
        reason: String,
    )
}
