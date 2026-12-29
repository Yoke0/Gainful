package com.yoke.gainful.network.di

import com.yoke.gainful.common.BuildConfig
import com.yoke.gainful.ksafe.SecureTokenStorage
import com.yoke.gainful.network.createPlatformHttpClient
import com.yoke.gainful.network.device.PlatformDeviceInfoProvider
import com.yoke.gainful.network.device.PlatformDeviceInfoProviderImpl
import com.yoke.gainful.network.eastmoney.EastMoneyApi
import com.yoke.gainful.network.eastmoney.EastMoneyApiImpl
import com.yoke.gainful.network.platformUserAgent
import com.yoke.gainful.network.server.AuthenticatedApi
import com.yoke.gainful.network.server.AuthenticatedApiImpl
import com.yoke.gainful.network.server.DefaultSessionTokens
import com.yoke.gainful.network.server.KtorPushClient
import com.yoke.gainful.network.server.PublicApi
import com.yoke.gainful.network.server.PublicApiImpl
import com.yoke.gainful.network.server.PushClient
import com.yoke.gainful.network.server.ServerClientTimeouts
import com.yoke.gainful.network.server.SessionExpiryNotifier
import com.yoke.gainful.network.server.SessionTokens
import com.yoke.gainful.network.server.TransactionApi
import com.yoke.gainful.network.server.TransactionApiImpl
import com.yoke.gainful.network.server.WatchlistApi
import com.yoke.gainful.network.server.WatchlistApiImpl
import com.yoke.gainful.network.server.configureServerClient
import com.yoke.gainful.network.server.installBearerAuth
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.core.qualifier.named
import org.koin.dsl.module

val networkModule =
    module {
        single {
            Json {
                ignoreUnknownKeys = true
            }
        }
        single {
            createPlatformHttpClient().config {
                install(ContentNegotiation) {
                    json(get<Json>())
                }
            }
        }
        single<EastMoneyApi> { EastMoneyApiImpl(get(), get()) }
        single { SessionExpiryNotifier() }
        single<SessionTokens> { DefaultSessionTokens(get<SecureTokenStorage>()) }
        single<PlatformDeviceInfoProvider> { PlatformDeviceInfoProviderImpl() }

        // Public client — no auth, for login/register/refresh
        single(named("publicHttpClient")) {
            createPlatformHttpClient().config {
                configureServerClient(
                    json = get<Json>(),
                    baseUrl = BuildConfig.SERVER_BASE_URL,
                    timeouts = serverTimeouts(),
                    userAgent = platformUserAgent(),
                )
            }
        }

        // Auth client — with Bearer auth, auto token attachment + refresh
        single(named("authHttpClient")) {
            val sessionTokens = get<SessionTokens>()
            val publicApi = get<PublicApi>()
            createPlatformHttpClient().config {
                configureServerClient(
                    json = get<Json>(),
                    baseUrl = BuildConfig.SERVER_BASE_URL,
                    timeouts = serverTimeouts(),
                )
                installBearerAuth(sessionTokens, publicApi)
            }
        }

        single<PublicApi> {
            PublicApiImpl(
                client = get(named("publicHttpClient")),
                tokenStorage = get<SessionTokens>(),
                sessionExpiryNotifier = get<SessionExpiryNotifier>(),
            )
        }
        single<AuthenticatedApi> {
            AuthenticatedApiImpl(
                client = get(named("authHttpClient")),
                rawClient = get(named("publicHttpClient")),
            )
        }
        single<TransactionApi> { TransactionApiImpl(get(named("authHttpClient"))) }
        single<WatchlistApi> { WatchlistApiImpl(get(named("authHttpClient"))) }
        single(named("pushHttpClient")) {
            createPlatformHttpClient().config {
                configureServerClient(
                    json = get<Json>(),
                    baseUrl = BuildConfig.SERVER_BASE_URL,
                    timeouts = serverTimeouts(),
                    userAgent = platformUserAgent(),
                )
                install(WebSockets)
            }
        }
        single<PushClient> {
            KtorPushClient(
                client = get(named("pushHttpClient")),
                tokenStorage = get<SessionTokens>(),
                baseUrl = BuildConfig.SERVER_BASE_URL,
            )
        }
    }

private fun serverTimeouts(): ServerClientTimeouts =
    ServerClientTimeouts(
        connectTimeoutMillis = BuildConfig.HTTP_CONNECT_TIMEOUT_MS,
        requestTimeoutMillis = BuildConfig.HTTP_REQUEST_TIMEOUT_MS,
        socketTimeoutMillis = BuildConfig.HTTP_SOCKET_TIMEOUT_MS,
    )
