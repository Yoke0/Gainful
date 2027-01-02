package com.yoke.gainful.server

import com.yoke.gainful.server.app.RoutingConfig
import com.yoke.gainful.server.app.configureRouting
import com.yoke.gainful.server.feature.account.AccountSecurityService
import com.yoke.gainful.server.feature.account.AvatarImageProcessor
import com.yoke.gainful.server.feature.account.AvatarService
import com.yoke.gainful.server.feature.account.SessionService
import com.yoke.gainful.server.feature.account.UserService
import com.yoke.gainful.server.feature.admin.AdminAuditService
import com.yoke.gainful.server.feature.admin.AdminGuard
import com.yoke.gainful.server.feature.admin.AdminService
import com.yoke.gainful.server.feature.admin.AdminSystemInfo
import com.yoke.gainful.server.feature.auth.AuthService
import com.yoke.gainful.server.feature.auth.LoginAttemptService
import com.yoke.gainful.server.feature.auth.VerificationConfig
import com.yoke.gainful.server.feature.auth.VerificationService
import com.yoke.gainful.server.feature.transactions.TransactionService
import com.yoke.gainful.server.feature.watchlist.WatchlistService
import com.yoke.gainful.server.infra.config.AdminConfig
import com.yoke.gainful.server.infra.config.ApiRateLimitConfig
import com.yoke.gainful.server.infra.config.AppEnv
import com.yoke.gainful.server.infra.config.CorsConfig
import com.yoke.gainful.server.infra.config.LoginAttemptLimitConfig
import com.yoke.gainful.server.infra.config.PasswordConfig
import com.yoke.gainful.server.infra.config.RateLimitConfig
import com.yoke.gainful.server.infra.config.RateLimitRule
import com.yoke.gainful.server.infra.config.RequestBodyConfig
import com.yoke.gainful.server.infra.config.UploadConfig
import com.yoke.gainful.server.infra.config.WebSessionConfig
import com.yoke.gainful.server.infra.email.EmailMessage
import com.yoke.gainful.server.infra.email.EmailOutboxService
import com.yoke.gainful.server.infra.email.EmailOutboxWorker
import com.yoke.gainful.server.infra.email.EmailOutboxWorkerConfig
import com.yoke.gainful.server.infra.email.EmailSender
import com.yoke.gainful.server.infra.email.EmailTemplateRenderer
import com.yoke.gainful.server.infra.http.configureRequestId
import com.yoke.gainful.server.infra.http.configureSecurity
import com.yoke.gainful.server.infra.http.configureStatusPages
import com.yoke.gainful.server.infra.security.token.JwtTokenService
import com.yoke.gainful.server.infra.security.token.TokenConfig
import com.yoke.gainful.server.infra.security.token.TokenService
import com.yoke.gainful.server.infra.storage.FileStorage
import com.yoke.gainful.server.infra.storage.LocalFileStorage
import com.yoke.gainful.server.infra.sync.SyncOutboxPoller
import com.yoke.gainful.server.infra.sync.SyncOutboxRecorder
import com.yoke.gainful.server.infra.sync.SyncWatermarkService
import com.yoke.gainful.server.infra.util.CodeCipher
import com.yoke.gainful.server.infra.util.PasswordUtils
import com.yoke.gainful.server.sync.NoOpSyncHintRecorder
import com.yoke.gainful.server.sync.SyncEventHub
import com.yoke.gainful.server.sync.SyncEventPublisher
import com.yoke.gainful.server.sync.SyncHintRecorder
import com.yoke.gainful.server.sync.SyncPushConfig
import com.yoke.gainful.server.sync.SyncPushHandler
import com.yoke.gainful.server.sync.SyncWatermarkProvider
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.websocket.WebSockets
import kotlinx.coroutines.launch
import org.koin.dsl.module
import org.koin.ktor.ext.inject
import org.koin.ktor.plugin.Koin
import kotlin.time.Clock
import kotlin.time.Instant

internal const val TEST_JWT_SECRET = "test-secret"
internal const val TEST_ISSUER = "test-issuer"
internal const val TEST_AUDIENCE = "test-audience"
internal const val TEST_REALM = "test-realm"
internal const val TEST_PASSWORD_ITERATIONS = 1_000
internal const val TEST_VERIFICATION_CODE = "123456"
internal val TEST_PASSWORD_UTILS = PasswordUtils(TEST_PASSWORD_ITERATIONS)
internal val TEST_PASSWORD_CONFIG = PasswordConfig(iterations = TEST_PASSWORD_ITERATIONS)

internal fun testPasswordHash(password: String = "12345678"): String = TEST_PASSWORD_UTILS.hashPassword(password)

internal val TEST_TOKEN_CONFIG =
    TokenConfig(
        issuer = TEST_ISSUER,
        audience = TEST_AUDIENCE,
        realm = TEST_REALM,
        secret = TEST_JWT_SECRET,
        expiresIn = 600_000,
        refreshExpiresIn = 2_592_000_000,
    )

internal val DEFAULT_TEST_RATE_LIMIT_CONFIG =
    RateLimitConfig(
        login =
            LoginAttemptLimitConfig(
                windowMillis = 900_000,
                maxFailures = 5,
                lockMillis = 900_000,
                ipWindowMillis = 900_000,
                ipMaxFailures = 30,
            ),
        register = RateLimitRule(limit = 3, windowMillis = 3_600_000),
        refresh = RateLimitRule(limit = 30, windowMillis = 60_000),
        verification = RateLimitRule(limit = 60, windowMillis = 60_000),
        passwordReset = RateLimitRule(limit = 10, windowMillis = 900_000),
        avatarUpload = RateLimitRule(limit = 10, windowMillis = 60_000),
        api =
            ApiRateLimitConfig(
                authenticated = RateLimitRule(limit = 120, windowMillis = 60_000),
                unauthenticated = RateLimitRule(limit = 60, windowMillis = 60_000),
            ),
        cleanupIntervalMillis = 300_000,
    )

internal fun testRoutingConfig(
    environment: AppEnv = AppEnv.DEVELOPMENT,
    cors: CorsConfig = CorsConfig(emptyList()),
    requestBody: RequestBodyConfig = RequestBodyConfig(jsonMaxBytes = 256 * 1024),
    rateLimit: RateLimitConfig = DEFAULT_TEST_RATE_LIMIT_CONFIG,
    trustedProxies: Set<String> = emptySet(),
    syncPushEnabled: Boolean = false,
) = RoutingConfig(
    environment = environment,
    cors = cors,
    requestBody = requestBody,
    rateLimit = rateLimit,
    trustedProxies = trustedProxies,
    syncPushEnabled = syncPushEnabled,
)

internal fun Application.installTestServer(
    routingConfig: RoutingConfig = testRoutingConfig(),
    uploadConfig: UploadConfig = UploadConfig("test-uploads", 2 * 1024 * 1024),
    clock: () -> Instant = { Clock.System.now() },
    emailSender: EmailSender = RecordingEmailSender(),
    verificationCode: String = TEST_VERIFICATION_CODE,
    verificationConfig: VerificationConfig = VerificationConfig(),
    webSession: WebSessionConfig = WebSessionConfig(),
    adminEmails: Set<String> = emptySet(),
) {
    install(ContentNegotiation) { json() }
    configureRequestId()
    configureStatusPages(TEST_TOKEN_CONFIG.realm)
    install(Koin) {
        modules(
            module {
                single { uploadConfig }
                single<FileStorage> { LocalFileStorage(get<UploadConfig>().dir) }
                single { AvatarImageProcessor() }
                single<TokenService> { JwtTokenService() }
                single { TEST_TOKEN_CONFIG }
                single { webSession }
                single { routingConfig.environment }
                single { TEST_PASSWORD_CONFIG }
                single { TEST_PASSWORD_UTILS }
                single { CodeCipher(TEST_JWT_SECRET) }
                single { EmailTemplateRenderer() }
                single<EmailSender> { emailSender }
                single {
                    EmailOutboxService(
                        codeCipher = get(),
                        sentRetentionDays = 7,
                        failedRetentionDays = 30,
                    )
                }
                single {
                    EmailOutboxWorker(
                        outboxService = get(),
                        sender = get(),
                        renderer = get(),
                        fromAddress = "noreply@test.com",
                        config =
                            EmailOutboxWorkerConfig(
                                pollIntervalMillis = 1_000,
                                retryDelayMillis = 60_000,
                                maxAttempts = 10,
                                batchSize = 20,
                            ),
                    )
                }
                single {
                    VerificationService(
                        tokenConfig = get(),
                        emailOutboxService = get(),
                        config = verificationConfig,
                        clock = clock,
                        codeGenerator = { verificationCode },
                    )
                }
                single { LoginAttemptService(routingConfig.rateLimit.login, clock) }
                single { SyncPushConfig() }
                single { SyncEventHub(get()) }
                single<SyncEventPublisher> { get<SyncEventHub>() }
                single<SyncWatermarkProvider> { SyncWatermarkService(get(), get()) }
                single { SyncOutboxRecorder() }
                single<SyncHintRecorder> {
                    if (routingConfig.syncPushEnabled) get<SyncOutboxRecorder>() else NoOpSyncHintRecorder
                }
                single { SyncOutboxPoller(get(), get()) }
                single { SyncPushHandler(get(), get(), get()) }
                single {
                    AuthService(
                        tokenConfig = get(),
                        sessionService = get(),
                        tokenService = get(),
                        loginAttemptService = get(),
                        verificationService = get(),
                        emailOutboxService = get(),
                        passwordUtils = get(),
                        passwordConfig = get(),
                        syncEvents = get(),
                        clock = clock,
                    )
                }
                single {
                    AccountSecurityService(
                        sessionService = get(),
                        loginAttemptService = get(),
                        passwordUtils = get(),
                        passwordConfig = get(),
                        verificationService = get(),
                        emailOutboxService = get(),
                        userService = get(),
                        syncEvents = get(),
                        clock = clock,
                    )
                }
                single { UserService(get()) }
                single { SessionService(get(), get()) }
                single { AdminConfig(adminEmails) }
                single {
                    AdminSystemInfo(
                        environment = routingConfig.environment.name.lowercase(),
                        version = "test",
                        dbDriver = "org.h2.Driver",
                        emailProvider = "logging",
                        syncPushEnabled = routingConfig.syncPushEnabled,
                        accessTtlSeconds = 600,
                        refreshTtlSeconds = 2_592_000,
                        apiRateLimit = routingConfig.rateLimit.api.authenticated.limit,
                        apiRateLimitWindowSeconds = routingConfig.rateLimit.api.authenticated.windowMillis / 1_000,
                        jsonBodyMaxBytes = routingConfig.requestBody.jsonMaxBytes,
                        avatarMaxBytes = uploadConfig.maxFileSizeBytes,
                    )
                }
                single { AdminAuditService(get(), clock) }
                single { AdminGuard(get(), get()) }
                single { AdminService(get(), get(), get(), clock) }
                single { TransactionService(syncHints = get()) }
                single { WatchlistService(syncHints = get()) }
                single { AvatarService(get(), get(), get(), get()) }
            },
        )
    }
    configureSecurity(TEST_TOKEN_CONFIG, webSession)
    if (routingConfig.syncPushEnabled) {
        install(WebSockets) {
            pingPeriodMillis = 25_000
            timeoutMillis = 10_000
            maxFrameSize = 4L * 1024
        }
        val syncOutboxPoller by inject<SyncOutboxPoller>()
        launch { syncOutboxPoller.run() }
    }
    configureRouting(routingConfig)
}

internal class RecordingEmailSender : EmailSender {
    val messages = mutableListOf<EmailMessage>()

    override suspend fun send(message: EmailMessage) {
        messages += message
    }
}
