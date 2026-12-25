package com.yoke.gainful.server.config

import com.yoke.gainful.server.email.EmailSender
import com.yoke.gainful.server.email.EmailTemplateRenderer
import com.yoke.gainful.server.email.LoggingEmailSender
import com.yoke.gainful.server.email.SmtpEmailSender
import com.yoke.gainful.server.security.token.JwtTokenService
import com.yoke.gainful.server.security.token.TokenService
import com.yoke.gainful.server.service.AccountSecurityService
import com.yoke.gainful.server.service.AuthService
import com.yoke.gainful.server.service.AvatarService
import com.yoke.gainful.server.service.EmailOutboxService
import com.yoke.gainful.server.service.EmailOutboxWorker
import com.yoke.gainful.server.service.EmailOutboxWorkerConfig
import com.yoke.gainful.server.service.LoginAttemptService
import com.yoke.gainful.server.service.SessionService
import com.yoke.gainful.server.service.TransactionService
import com.yoke.gainful.server.service.UserService
import com.yoke.gainful.server.service.VerificationService
import com.yoke.gainful.server.service.WatchlistService
import com.yoke.gainful.server.util.CodeCipher
import com.yoke.gainful.server.util.PasswordUtils
import org.koin.dsl.module

fun serverModule(config: AppConfig) =
    module {
        single { config.jwt }
        single { config.upload }
        single { config.password }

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

        single { LoginAttemptService(config.rateLimit.login) }
        single { AuthService(get(), get(), get(), get(), get(), get(), get(), get()) }
        single { AccountSecurityService(get(), get(), get(), get(), get(), get(), get()) }
        single { UserService() }
        single { SessionService(get()) }
        single { TransactionService(config.transactions) }
        single { WatchlistService() }
        single { AvatarService(get()) }
    }
