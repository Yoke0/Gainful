package com.yoke.gainful.server.feature.market

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.yoke.gainful.api.rest.MARKET_PROXY
import com.yoke.gainful.server.infra.http.configureRequestId
import com.yoke.gainful.server.infra.http.configureStatusPages
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MarketProxyRoutesTest {
    private val servers = mutableListOf<HttpServer>()

    @AfterTest
    fun stopServers() {
        servers.forEach { it.stop(0) }
        servers.clear()
    }

    @Test
    fun `rejects unsupported targets`() =
        testApplication {
            application { testModule(proxyTargets = setOf("https://allowed.example")) }

            val response =
                client.get(MARKET_PROXY) {
                    parameter("target", "https://evil.example")
                }

            assertEquals(HttpStatusCode.BadRequest, response.status)
        }

    @Test
    fun `forwards query parameters except target duplicates`() =
        testApplication {
            val target =
                localTarget { exchange ->
                    val query = exchange.requestURI.rawQuery.orEmpty()
                    val body = query.toByteArray()
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
            application { testModule(proxyTargets = setOf(target)) }

            val response =
                client.get(MARKET_PROXY) {
                    parameter("target", target)
                    parameter("secid", "1")
                    parameter("target", "evil")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals("secid=1", response.bodyAsText())
        }

    @Test
    fun `rejects response bodies larger than the limit`() =
        testApplication {
            val target =
                localTarget { exchange ->
                    val body = ByteArray(11) { 'a'.code.toByte() }
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
            application {
                testModule(
                    proxyTargets = setOf(target),
                    maxResponseBytes = 10,
                )
            }

            val response =
                client.get(MARKET_PROXY) {
                    parameter("target", target)
                }

            assertEquals(HttpStatusCode.BadGateway, response.status)
        }

    @Test
    fun `rejects a stalled response body`() =
        testApplication {
            val target =
                localTarget { exchange ->
                    exchange.sendResponseHeaders(200, 0)
                    exchange.responseBody.write('{'.code)
                    exchange.responseBody.flush()
                    Thread.sleep(3_000)
                    exchange.responseBody.close()
                }
            application {
                testModule(
                    proxyTargets = setOf(target),
                    bodyReadTimeoutSeconds = 1,
                )
            }

            val response =
                client.get(MARKET_PROXY) {
                    parameter("target", target)
                }

            assertEquals(HttpStatusCode.BadGateway, response.status)
        }

    private fun Application.testModule(
        proxyTargets: Set<String>,
        maxResponseBytes: Int = 5 * 1024 * 1024,
        bodyReadTimeoutSeconds: Long = 15,
    ) {
        configureRequestId()
        configureStatusPages("test")
        install(ContentNegotiation) { json() }
        routing {
            marketProxyRoutes(
                proxyTargets = proxyTargets,
                requestTimeoutSeconds = 5,
                bodyReadTimeoutSeconds = bodyReadTimeoutSeconds,
                maxResponseBytes = maxResponseBytes,
            )
        }
    }

    private fun localTarget(handler: (HttpExchange) -> Unit): String {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange -> handler(exchange) }
        server.start()
        servers += server
        return "http://127.0.0.1:${server.address.port}/"
    }
}
