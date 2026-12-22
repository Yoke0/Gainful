package com.yoke.gainful.network

import com.yoke.gainful.api.AuthResponse
import com.yoke.gainful.api.FailureResponse
import com.yoke.gainful.api.LoginRequest
import com.yoke.gainful.api.RefreshTokenResponse
import com.yoke.gainful.api.RegisterRequest
import com.yoke.gainful.network.server.PublicApi
import com.yoke.gainful.network.server.ServerRetryPolicy
import com.yoke.gainful.network.server.configureServerClient
import com.yoke.gainful.network.server.installBearerAuth
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class AuthClientRefreshTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `concurrent 401 responses refresh only once`() =
        runTest {
            val publicApi = CountingPublicApi()
            val storage = FakeTokenStorage("old-access", "old-refresh")
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/api/protected" -> {
                            if (request.headers[HttpHeaders.Authorization] == "Bearer new-access") {
                                respond(
                                    content = "{}",
                                    status = HttpStatusCode.OK,
                                    headers = jsonHeaders(),
                                )
                            } else {
                                respond(
                                    content =
                                        json.encodeToString(
                                            FailureResponse("UNAUTHORIZED", "Invalid token", "req-unauthorized"),
                                        ),
                                    status = HttpStatusCode.Unauthorized,
                                    headers = jsonHeaders("req-unauthorized"),
                                )
                            }
                        }

                        else -> {
                            error("Unexpected request: ${request.url}")
                        }
                    }
                }
            val client =
                HttpClient(engine) {
                    configureServerClient(
                        json = json,
                        baseUrl = "http://localhost",
                        retryPolicy = ServerRetryPolicy(maxRetries = 0),
                    )
                    installBearerAuth(storage, publicApi)
                }

            val statuses =
                coroutineScope {
                    listOf(
                        async { client.get("/api/protected").status },
                        async { client.get("/api/protected").status },
                    ).awaitAll()
                }

            assertEquals(listOf(HttpStatusCode.OK, HttpStatusCode.OK), statuses)
            assertEquals(1, publicApi.refreshCalls)
        }

    private fun jsonHeaders(requestId: String? = null): Headers =
        Headers.build {
            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            if (requestId != null) append("X-Request-Id", requestId)
        }

    private class CountingPublicApi : PublicApi {
        var refreshCalls = 0
            private set

        override suspend fun register(request: RegisterRequest): AuthResponse = error("not used")

        override suspend fun login(request: LoginRequest): AuthResponse = error("not used")

        override suspend fun refreshToken(refreshToken: String): RefreshTokenResponse {
            refreshCalls++
            delay(10)
            return RefreshTokenResponse("new-access", "new-refresh")
        }

        override suspend fun logout() = Unit
    }
}
