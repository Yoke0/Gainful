package com.yoke.gainful.server.app

import com.yoke.gainful.server.feature.account.AccountSecurityService
import com.yoke.gainful.server.feature.account.AvatarFileCleanupService
import com.yoke.gainful.server.feature.account.AvatarImageProcessor
import com.yoke.gainful.server.feature.account.AvatarService
import com.yoke.gainful.server.feature.account.SessionService
import com.yoke.gainful.server.feature.account.UserService
import com.yoke.gainful.server.feature.admin.AdminAuditService
import com.yoke.gainful.server.feature.admin.AdminGuard
import com.yoke.gainful.server.feature.admin.AdminService
import com.yoke.gainful.server.feature.admin.adminSystemInfo
import com.yoke.gainful.server.feature.auth.AuthService
import com.yoke.gainful.server.feature.auth.LoginAttemptService
import com.yoke.gainful.server.feature.auth.VerificationService
import com.yoke.gainful.server.feature.transactions.TransactionService
import com.yoke.gainful.server.feature.watchlist.WatchlistService
import com.yoke.gainful.server.infra.config.AppConfig
import com.yoke.gainful.server.infra.config.AppEnv
import com.yoke.gainful.server.infra.email.EmailOutboxService
import com.yoke.gainful.server.infra.email.EmailOutboxWorker
import com.yoke.gainful.server.infra.email.EmailOutboxWorkerConfig
import com.yoke.gainful.server.infra.email.EmailSender
import com.yoke.gainful.server.infra.email.EmailTemplateRenderer
import com.yoke.gainful.server.infra.email.LoggingEmailSender
import com.yoke.gainful.server.infra.email.SmtpEmailSender
import com.yoke.gainful.server.infra.security.token.JwtTokenService
import com.yoke.gainful.server.infra.security.token.TokenService
import com.yoke.gainful.server.infra.storage.FileStorage
import com.yoke.gainful.server.infra.storage.LocalFileStorage
import com.yoke.gainful.server.infra.sync.SyncOutboxPoller
import com.yoke.gainful.server.infra.sync.SyncOutboxRecorder
import com.yoke.gainful.server.infra.sync.SyncWatermarkService
import com.yoke.gainful.server.infra.util.CodeCipher
import com.yoke.gainful.server.infra.util.PasswordUtils
import com.yoke.gainful.server.sync.NoOpSyncEventPublisher
import com.yoke.gainful.server.sync.NoOpSyncHintRecorder
import com.yoke.gainful.server.sync.SyncEventHub
import com.yoke.gainful.server.sync.SyncEventPublisher
import com.yoke.gainful.server.sync.SyncHintRecorder
import com.yoke.gainful.server.sync.SyncPushConfig
import com.yoke.gainful.server.sync.SyncPushHandler
import com.yoke.gainful.server.sync.SyncWatermarkProvider
import org.koin.dsl.module

fun serverModule(config: AppConfig) =
    module {
        single<AppEnv> { config.environment }
        single { config.webSession }
        single { config.jwt }
        single { config.upload }
        single { config.password }
        single<FileStorage> { LocalFileStorage(config.upload.dir) }
        single { AvatarImageProcessor() }
        single { AvatarFileCleanupService(get()) }

        single<TokenService> { JwtTokenService() }
        single { PasswordUtils(config.password.iterations) }
        single { CodeCipher(config.jwt.secret) }
        single { EmailTemplateRenderer(assetsBaseUrl = config.email.assetsBaseUrl) }
        single<EmailSender> {
            when (config.email.provider) {
                "logging" -> LoggingEmailSender(includeBody = config.email.loggingIncludeBody)
                "smtp" -> SmtpEmailSender(config.email.smtp)
                else -> error("Unsupported email provider '${config.email.provider}'")
            }
        }
        single {
            EmailOutboxService(
                codeCipher = get(),
                sentRetentionDays = config.email.outbox.sentRetentionDays,
                failedRetentionDays = config.email.outbox.failedRetentionDays,
            )
        }
        single {
            EmailOutboxWorker(
                outboxService = get(),
                sender = get(),
                renderer = get(),
                fromAddress = config.email.from,
                config =
                    EmailOutboxWorkerConfig(
                        pollIntervalMillis = config.email.outbox.pollIntervalMillis,
                        retryDelayMillis = config.email.outbox.retryDelayMillis,
                        maxAttempts = config.email.outbox.maxAttempts,
                        batchSize = config.email.outbox.batchSize,
                    ),
            )
        }
        single { VerificationService(get(), get()) }

        single { SyncPushConfig() }
        single { SyncEventHub(get()) }
        single<SyncEventPublisher> {
            if (config.syncPushEnabled) get<SyncEventHub>() else NoOpSyncEventPublisher
        }
        single<SyncWatermarkProvider> { SyncWatermarkService(get(), get()) }
        single { SyncOutboxRecorder() }
        single<SyncHintRecorder> {
            if (config.syncPushEnabled) get<SyncOutboxRecorder>() else NoOpSyncHintRecorder
        }
        single { SyncOutboxPoller(get(), get()) }
        single { SyncPushHandler(get(), get(), get()) }

        single { LoginAttemptService(config.rateLimit.login) }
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
            )
        }
        single { UserService(get()) }
        single { SessionService(get(), get()) }
        single { config.admin }
        single { adminSystemInfo(config) }
        single { AdminAuditService(get()) }
        single { AdminGuard(get(), get()) }
        single { AdminService(get(), get(), get()) }
        single { TransactionService(config.transactions, get()) }
        single { WatchlistService(get()) }
        single { AvatarService(get(), get(), get(), get()) }
    }
