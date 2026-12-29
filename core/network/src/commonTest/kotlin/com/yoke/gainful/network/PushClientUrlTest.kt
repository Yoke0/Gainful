package com.yoke.gainful.network

import com.yoke.gainful.network.server.pushWebSocketUrl
import kotlin.test.Test
import kotlin.test.assertEquals

class PushClientUrlTest {
    @Test
    fun `websocket URL appends the events path to the server base URL`() {
        assertEquals(
            "ws://server.example:8081/api/sync/events",
            pushWebSocketUrl("http://server.example:8081"),
        )
        assertEquals(
            "wss://gainful.example/prefix/api/sync/events",
            pushWebSocketUrl("https://gainful.example/prefix/"),
        )
    }
}
