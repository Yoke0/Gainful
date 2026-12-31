package com.yoke.gainful.server.feature.market

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.MARKET_PROXY
import com.yoke.gainful.api.rest.MarketDataEndpoints
import com.yoke.gainful.server.infra.http.ValidationException
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLParameter
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private val defaultUpstreamClient =
    HttpClient
        .newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build()

private val responseDeadlineScheduler =
    Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "market-proxy-response-deadline").apply { isDaemon = true }
    }

fun Route.marketProxyRoutes(
    upstreamClient: HttpClient = defaultUpstreamClient,
    proxyTargets: Set<String> = MarketDataEndpoints.proxyTargets,
    requestTimeoutSeconds: Long = REQUEST_TIMEOUT_SECONDS,
    bodyReadTimeoutSeconds: Long = BODY_READ_TIMEOUT_SECONDS,
    maxResponseBytes: Int = MAX_RESPONSE_BYTES,
) {
    get(MARKET_PROXY) {
        val target =
            call.request.queryParameters["target"]
                ?: throw ValidationException("Missing market data target")
        if (target !in proxyTargets) {
            throw ValidationException("Unsupported market data target")
        }
        val forwardedQuery =
            call.request.queryParameters
                .entries()
                .filter { it.key != "target" }
                .flatMap { entry -> entry.value.map { value -> entry.key to value } }
                .joinToString("&") { (key, value) ->
                    "${key.encodeURLParameter()}=${value.encodeURLParameter()}"
                }
        val uri =
            try {
                URI(if (forwardedQuery.isEmpty()) target else "$target?$forwardedQuery")
            } catch (_: IllegalArgumentException) {
                throw ValidationException("Invalid market data query")
            }
        val body =
            withContext(Dispatchers.IO) {
                val request =
                    HttpRequest
                        .newBuilder(uri)
                        .timeout(Duration.ofSeconds(requestTimeoutSeconds))
                        .header("Accept", "application/json")
                        .GET()
                        .build()
                val response =
                    try {
                        upstreamClient.send(request, HttpResponse.BodyHandlers.ofInputStream())
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw Failure.Http(HttpStatusCode.BadGateway, "Market data unavailable")
                    } catch (_: Exception) {
                        throw Failure.Http(HttpStatusCode.BadGateway, "Market data unavailable")
                    }
                if (response.statusCode() !in 200..299) {
                    response.body().close()
                    throw Failure.Http(HttpStatusCode.BadGateway, "Market data unavailable")
                }
                val stream = response.body()
                val closeTask =
                    responseDeadlineScheduler.schedule(
                        { stream.close() },
                        bodyReadTimeoutSeconds,
                        TimeUnit.SECONDS,
                    )
                try {
                    val bytes = stream.readNBytes(maxResponseBytes + 1)
                    if (bytes.size > maxResponseBytes) {
                        throw Failure.Http(HttpStatusCode.BadGateway, "Market data unavailable")
                    }
                    bytes.decodeToString()
                } catch (e: Failure.Http) {
                    throw e
                } catch (_: Exception) {
                    throw Failure.Http(HttpStatusCode.BadGateway, "Market data unavailable")
                } finally {
                    closeTask.cancel(false)
                    stream.close()
                }
            }
        call.respondText(body, ContentType.Application.Json)
    }
}

private const val MAX_RESPONSE_BYTES = 5 * 1024 * 1024
private const val REQUEST_TIMEOUT_SECONDS = 15L
private const val BODY_READ_TIMEOUT_SECONDS = 15L
