package com.yoke.gainful.network

import com.yoke.gainful.api.rest.AvatarHistoryItem
import com.yoke.gainful.api.rest.AvatarHistoryResponse
import com.yoke.gainful.api.rest.SessionResponse
import com.yoke.gainful.network.server.AuthenticatedApiImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuthenticatedApiImplTest {
    private fun pngBytes(): ByteArray =
        byteArrayOf(
            0x89.toByte(),
            0x50,
            0x4E,
            0x47,
            0x0D,
            0x0A,
            0x1A,
            0x0A,
        ) + ByteArray(8)

    private fun jpegBytes(): ByteArray =
        byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(8)

    private fun webpBytes(): ByteArray =
        ByteArray(16).also { bytes ->
            "RIFF".encodeToByteArray().copyInto(bytes, 0)
            "WEBP".encodeToByteArray().copyInto(bytes, 8)
        }

    @Test
    fun `uploadAvatar sends the detected PNG mime type`() =
        runTest {
            val body = uploadAndCaptureBody(pngBytes(), "avatar.jpg")

            assertTrue(body.contains("Content-Type: image/png", ignoreCase = true))
            assertFalse(body.contains("Content-Type: image/jpeg", ignoreCase = true))
        }

    @Test
    fun `uploadAvatar sends the detected JPEG mime type`() =
        runTest {
            val body = uploadAndCaptureBody(jpegBytes(), "avatar.png")

            assertTrue(body.contains("Content-Type: image/jpeg", ignoreCase = true))
            assertFalse(body.contains("Content-Type: image/png", ignoreCase = true))
        }

    @Test
    fun `uploadAvatar sends the detected WEBP mime type`() =
        runTest {
            val body = uploadAndCaptureBody(webpBytes(), "avatar.jpg")

            assertTrue(body.contains("Content-Type: image/webp", ignoreCase = true))
        }

    @Test
    fun `uploadAvatar falls back to octet stream for unknown bytes`() =
        runTest {
            val body = uploadAndCaptureBody(ByteArray(16) { 1 }, "avatar.jpg")

            assertTrue(body.contains("Content-Type: application/octet-stream", ignoreCase = true))
        }

    @Test
    fun `getSessions fetches and maps sessions including current marker`() =
        runTest {
            var method: HttpMethod? = null
            var path: String? = null
            val engine =
                MockEngine { request ->
                    method = request.method
                    path = request.url.encodedPath
                    respond(
                        content =
                            """
                            [
                              {
                                "id": "session-1",
                                "deviceInfo": "Desktop",
                                "ipAddress": "203.0.113.10",
                                "createdAt": 1700000000000,
                                "isRevoked": false,
                                "isCurrent": true
                              },
                              {
                                "id": "session-2",
                                "createdAt": 1700000100000,
                                "isCurrent": false
                              }
                            ]
                            """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val client =
                HttpClient(engine) {
                    install(ContentNegotiation) {
                        json()
                    }
                }
            val api = AuthenticatedApiImpl(client)

            val sessions = api.getSessions()

            assertEquals(HttpMethod.Get, method)
            assertEquals("/api/users/sessions", path)
            assertEquals(
                listOf(
                    SessionResponse(
                        id = "session-1",
                        deviceInfo = "Desktop",
                        ipAddress = "203.0.113.10",
                        createdAt = 1_700_000_000_000L,
                        isRevoked = false,
                        isCurrent = true,
                    ),
                    SessionResponse(
                        id = "session-2",
                        deviceInfo = null,
                        ipAddress = null,
                        createdAt = 1_700_000_100_000L,
                        isRevoked = false,
                        isCurrent = false,
                    ),
                ),
                sessions,
            )
        }

    @Test
    fun `getAvatarHistory fetches the current avatar and retained versions`() =
        runTest {
            var method: HttpMethod? = null
            var path: String? = null
            val engine =
                MockEngine { request ->
                    method = request.method
                    path = request.url.encodedPath
                    respond(
                        content =
                            """
                            {
                              "currentAvatarUrl": "/avatars/current.jpg",
                              "items": [
                                {
                                  "fileId": "file-1",
                                  "avatarUrl": "/avatars/current.jpg",
                                  "createdAt": 1700000000000,
                                  "lastUsedAt": 1700000100000,
                                  "isCurrent": true
                                },
                                {
                                  "fileId": "file-2",
                                  "avatarUrl": "/avatars/previous.jpg",
                                  "createdAt": 1699990000000,
                                  "lastUsedAt": 1700000000000,
                                  "isCurrent": false
                                }
                              ]
                            }
                            """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val client =
                HttpClient(engine) {
                    install(ContentNegotiation) {
                        json()
                    }
                }
            val api = AuthenticatedApiImpl(client)

            val history = api.getAvatarHistory()

            assertEquals(HttpMethod.Get, method)
            assertEquals("/api/users/avatar/history", path)
            assertEquals(
                AvatarHistoryResponse(
                    currentAvatarUrl = "/avatars/current.jpg",
                    items =
                        listOf(
                            AvatarHistoryItem(
                                fileId = "file-1",
                                avatarUrl = "/avatars/current.jpg",
                                createdAt = 1_700_000_000_000L,
                                lastUsedAt = 1_700_000_100_000L,
                                isCurrent = true,
                            ),
                            AvatarHistoryItem(
                                fileId = "file-2",
                                avatarUrl = "/avatars/previous.jpg",
                                createdAt = 1_699_990_000_000L,
                                lastUsedAt = 1_700_000_000_000L,
                                isCurrent = false,
                            ),
                        ),
                ),
                history,
            )
        }

    @Test
    fun `restoreAvatar posts the file id and returns the restored url`() =
        runTest {
            var method: HttpMethod? = null
            var path: String? = null
            val engine =
                MockEngine { request ->
                    method = request.method
                    path = request.url.encodedPath
                    respond(
                        content = """{"avatarUrl":"/avatars/restored.jpg"}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val client =
                HttpClient(engine) {
                    install(ContentNegotiation) {
                        json()
                    }
                }
            val api = AuthenticatedApiImpl(client)

            val avatarUrl = api.restoreAvatar("file-1")

            assertEquals(HttpMethod.Post, method)
            assertEquals("/api/users/avatar/history/file-1/restore", path)
            assertEquals("/avatars/restored.jpg", avatarUrl)
        }

    @Test
    fun `revokeSession deletes the session by id`() =
        runTest {
            var method: HttpMethod? = null
            var path: String? = null
            val engine =
                MockEngine { request ->
                    method = request.method
                    path = request.url.encodedPath
                    respond(content = "", status = HttpStatusCode.OK)
                }
            val api = AuthenticatedApiImpl(HttpClient(engine))

            api.revokeSession("session-1")

            assertEquals(HttpMethod.Delete, method)
            assertEquals("/api/users/sessions/session-1", path)
        }

    @Test
    fun `revokeStagedSession sends the explicit token through the raw client`() =
        runTest {
            var method: HttpMethod? = null
            var authorization: String? = null
            val rawEngine =
                MockEngine { request ->
                    method = request.method
                    authorization = request.headers[HttpHeaders.Authorization]
                    respond(content = "", status = HttpStatusCode.OK)
                }
            val rawClient = HttpClient(rawEngine)
            val api = AuthenticatedApiImpl(client = HttpClient(MockEngine { error("unused") }), rawClient = rawClient)

            api.revokeStagedSession("pending-access")

            assertEquals(HttpMethod.Delete, method)
            assertEquals("Bearer pending-access", authorization)
        }

    private suspend fun uploadAndCaptureBody(
        imageBytes: ByteArray,
        fileName: String,
    ): String {
        var capturedBody = ""
        val engine =
            MockEngine { request ->
                capturedBody = request.body.toByteArray().decodeToString()
                respond(
                    content = """{"avatarUrl":"/avatars/test.png"}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        val client =
            HttpClient(engine) {
                install(ContentNegotiation) {
                    json()
                }
            }
        val api = AuthenticatedApiImpl(client)

        assertEquals("/avatars/test.png", api.uploadAvatar(imageBytes, fileName))
        return capturedBody
    }
}
