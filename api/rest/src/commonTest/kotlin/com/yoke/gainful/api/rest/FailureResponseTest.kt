package com.yoke.gainful.api.rest

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FailureResponseTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `serializes required fields`() {
        val error = FailureResponse(code = "NOT_FOUND", message = "Resource not found", requestId = "request-1")

        val encoded = json.encodeToString(error)

        assertTrue(encoded.contains("\"code\":\"NOT_FOUND\""))
        assertTrue(encoded.contains("\"message\":\"Resource not found\""))
        assertTrue(encoded.contains("\"requestId\":\"request-1\""))
        assertEquals(setOf("code", "message", "requestId"), json.parseToJsonElement(encoded).jsonObject.keys)
        assertEquals(error, json.decodeFromString<FailureResponse>(encoded))
    }
}
