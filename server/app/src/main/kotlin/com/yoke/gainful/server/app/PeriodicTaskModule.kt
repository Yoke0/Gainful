package com.yoke.gainful.server.app

import com.yoke.gainful.server.feature.account.AvatarFileCleanupService
import com.yoke.gainful.server.feature.auth.LoginAttemptService
import com.yoke.gainful.server.feature.auth.VerificationService
import com.yoke.gainful.server.infra.config.AppConfig
import com.yoke.gainful.server.infra.email.EmailOutboxService
import com.yoke.gainful.server.infra.task.PeriodicTask
import com.yoke.gainful.server.infra.task.PeriodicTaskRegistry
import org.koin.dsl.module
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

fun periodicTaskModule(config: AppConfig) =
    module {
        single {
            val logger = LoggerFactory.getLogger("com.yoke.gainful.server.PeriodicTasks")
            val loginAttemptService = get<LoginAttemptService>()
            val avatarFileCleanupService = get<AvatarFileCleanupService>()
            val verificationService = get<VerificationService>()
            val emailOutboxService = get<EmailOutboxService>()
            val cleanupInterval = config.rateLimit.cleanupIntervalMillis.milliseconds
            PeriodicTaskRegistry(
                listOf(
                    PeriodicTask(
                        name = "login-attempt-cleanup",
                        interval = cleanupInterval,
                    ) {
                        val removed = loginAttemptService.cleanupExpired()
                        if (removed > 0) {
                            logger.debug("Removed {} expired login attempt records", removed)
                        }
                    },
                    PeriodicTask(
                        name = "avatar-file-cleanup",
                        interval = 1.hours,
                    ) {
                        avatarFileCleanupService.cleanup(Clock.System.now(), 24.hours)
                    },
                    PeriodicTask(
                        name = "verification-cleanup",
                        interval = cleanupInterval,
                    ) {
                        verificationService.cleanupExpired()
                        emailOutboxService.cleanupExpired(Clock.System.now())
                    },
                ),
            )
        }
    }
