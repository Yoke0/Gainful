package com.yoke.gainful.server.feature.auth

import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.server.infra.config.LoginAttemptLimitConfig
import com.yoke.gainful.server.infra.database.LoginAttempts
import com.yoke.gainful.server.infra.util.canonicalIpLiteral
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.plus
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import org.jetbrains.exposed.v1.jdbc.upsert
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.util.concurrent.locks.ReentrantLock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class LoginAttemptService(
    private val config: LoginAttemptLimitConfig,
    private val clock: () -> Instant = { Clock.System.now() },
) {
    private val log = LoggerFactory.getLogger(LoginAttemptService::class.java)
    private val loginIpLocks = Array(LOGIN_LOCK_STRIPES) { ReentrantLock() }

    data class LoginAttemptDecision(
        val retryAfterSeconds: Long,
    ) {
        val isLocked: Boolean
            get() = retryAfterSeconds > 0
    }

    /**
     * Serializes login attempts from the same client IP. Both the account lock
     * (IP + username) and the IP total are keyed by IP, so this ensures concurrent
     * bursts cannot verify more passwords or record more failures than the thresholds.
     * The in-process lock matches the single-instance rate-limit deployment.
     */
    fun <T> withLoginIpLock(ipAddress: String?, block: () -> T): T {
        val lock = loginIpLocks[Math.floorMod(normalizeIp(ipAddress).hashCode(), loginIpLocks.size)]
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }

    fun checkLoginAllowed(ipAddress: String?, username: String): LoginAttemptDecision {
        val now = clock()
        val accountKey = accountKey(ipAddress, username)
        val ipKey = normalizeIp(ipAddress)
        val remainingMillis =
            transaction {
                deleteExpired(Scope.ACCOUNT, accountKey, now)
                deleteExpired(Scope.IP, ipKey, now)
                maxOf(
                    activeLockRemainingMillis(Scope.ACCOUNT, accountKey, now),
                    activeLockRemainingMillis(Scope.IP, ipKey, now),
                )
            }
        return LoginAttemptDecision(retryAfterSeconds = retryAfterSeconds(remainingMillis))
    }

    fun recordFailure(ipAddress: String?, username: String) {
        val now = clock()
        val nowUtc = now.toLocalDateTime(TimeZone.UTC)
        val accountKey = accountKey(ipAddress, username)
        val ipKey = normalizeIp(ipAddress)
        transaction {
            deleteExpired(Scope.ACCOUNT, accountKey, now)
            deleteExpired(Scope.IP, ipKey, now)
            incrementFailure(
                scope = Scope.ACCOUNT,
                key = accountKey,
                now = nowUtc,
                threshold = config.maxFailures,
                lockUntil = {
                    nowUtc.toInstant(TimeZone.UTC, TransitionHandler.USE_OFFSET_BEFORE)
                        .plus(config.lockMillis.milliseconds)
                        .toLocalDateTime(TimeZone.UTC)
                },
            )
            incrementFailure(
                scope = Scope.IP,
                key = ipKey,
                now = nowUtc,
                threshold = config.ipMaxFailures,
                lockUntil = { windowStart ->
                    windowStart.toInstant(TimeZone.UTC, TransitionHandler.USE_OFFSET_BEFORE)
                        .plus(config.ipWindowMillis.milliseconds)
                        .toLocalDateTime(TimeZone.UTC)
                },
            )
        }
    }

    fun recordSuccess(ipAddress: String?, username: String) {
        val accountKey = accountKey(ipAddress, username)
        transaction {
            LoginAttempts.deleteWhere {
                (LoginAttempts.scope eq Scope.ACCOUNT.value) and (LoginAttempts.key eq accountKey)
            }
        }
    }

    fun cleanupExpired(): Int {
        val now = clock()
        return transaction {
            deleteExpiredRows(Scope.ACCOUNT, now, config.windowMillis) +
                deleteExpiredRows(Scope.IP, now, config.ipWindowMillis)
        }
    }

    private fun incrementFailure(
        scope: Scope,
        key: String,
        now: LocalDateTime,
        threshold: Int,
        lockUntil: (LocalDateTime) -> LocalDateTime,
    ) {
        LoginAttempts.upsert(
            LoginAttempts.scope,
            LoginAttempts.key,
            onUpdate = {
                it[LoginAttempts.failureCount] = LoginAttempts.failureCount + 1
            },
        ) {
            it[LoginAttempts.scope] = scope.value
            it[LoginAttempts.key] = key
            it[windowStartedAt] = now
            it[failureCount] = 1
            it[lockedUntil] = null
        }

        // A concurrent successful login can delete the account row between the upsert
        // and this read; the IP increment still commits in that case.
        val row =
            LoginAttempts.selectAll().where {
                (LoginAttempts.scope eq scope.value) and (LoginAttempts.key eq key)
            }.singleOrNull() ?: return
        val currentCount = row[LoginAttempts.failureCount]
        if (currentCount >= threshold && row[LoginAttempts.lockedUntil] == null) {
            val lockEnd = lockUntil(row[LoginAttempts.windowStartedAt])
            LoginAttempts.update({
                (LoginAttempts.scope eq scope.value) and
                    (LoginAttempts.key eq key) and
                    (LoginAttempts.lockedUntil.isNull())
            }) {
                it[lockedUntil] = lockEnd
            }
            log.warn(
                "Login failure limit reached (scope={}, failures={}, lockedUntil={})",
                scope.value,
                currentCount,
                lockEnd,
            )
        }
    }

    private fun activeLockRemainingMillis(scope: Scope, key: String, now: Instant): Long {
        val row =
            LoginAttempts.selectAll().where {
                (LoginAttempts.scope eq scope.value) and (LoginAttempts.key eq key)
            }.singleOrNull() ?: return 0
        val lockedUntil = row[LoginAttempts.lockedUntil] ?: return 0
        if (lockedUntil <= now.toLocalDateTime(TimeZone.UTC)) return 0
        return (lockedUntil.toInstant(TimeZone.UTC, TransitionHandler.USE_OFFSET_BEFORE) - now).inWholeMilliseconds
    }

    private fun deleteExpired(scope: Scope, key: String, now: Instant) {
        val nowUtc = now.toLocalDateTime(TimeZone.UTC)
        val cutoff = (now - windowMillis(scope).milliseconds).toLocalDateTime(TimeZone.UTC)
        LoginAttempts.deleteWhere {
            (LoginAttempts.scope eq scope.value) and
                (LoginAttempts.key eq key) and
                expiredCondition(cutoff, nowUtc)
        }
    }

    private fun deleteExpiredRows(scope: Scope, now: Instant, windowMillis: Long): Int {
        val nowUtc = now.toLocalDateTime(TimeZone.UTC)
        val cutoff = (now - windowMillis.milliseconds).toLocalDateTime(TimeZone.UTC)
        return LoginAttempts.deleteWhere {
            (LoginAttempts.scope eq scope.value) and expiredCondition(cutoff, nowUtc)
        }
    }

    private fun expiredCondition(
        cutoff: LocalDateTime,
        now: LocalDateTime,
    ) =
        (LoginAttempts.lockedUntil lessEq now) or
            (LoginAttempts.lockedUntil.isNull() and (LoginAttempts.windowStartedAt lessEq cutoff))

    private fun windowMillis(scope: Scope): Long =
        when (scope) {
            Scope.ACCOUNT -> config.windowMillis
            Scope.IP -> config.ipWindowMillis
        }

    private fun accountKey(ipAddress: String?, username: String): String {
        val normalizedUsername = AccountRules.normalizeUsername(username)
        return "${normalizeIp(ipAddress)}:${sha256Hex(normalizedUsername)}"
    }

    private fun normalizeIp(ipAddress: String?): String =
        canonicalIpLiteral(ipAddress) ?: "unknown"

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> byte.toUByte().toString(16).padStart(2, '0') }

    private fun retryAfterSeconds(remainingMillis: Long): Long =
        if (remainingMillis <= 0) 0 else (remainingMillis + 999) / 1000

    private enum class Scope(val value: String) {
        ACCOUNT("login_account"),
        IP("login_ip"),
    }

    private companion object {
        private const val LOGIN_LOCK_STRIPES = 1024
    }
}
