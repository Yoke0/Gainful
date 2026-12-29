package com.yoke.gainful.server.infra.email

import com.yoke.gainful.server.infra.database.EmailOutbox
import com.yoke.gainful.server.infra.email.EmailTemplate
import com.yoke.gainful.server.infra.util.CodeCipher
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

@Serializable
data class EmailOutboxPayload(
    val codeCiphertext: String? = null,
    val locale: String = "zh",
)

data class OutboxMessage(
    val id: Uuid,
    val toEmail: String,
    val template: EmailTemplate,
    val payload: EmailOutboxPayload,
    val attempts: Int,
)

/**
 * Persists rendered-email intents. The verification code inside the payload is
 * encrypted; callers must invoke [enqueue] inside the same transaction that
 * persists the challenge.
 */
class EmailOutboxService(
    private val codeCipher: CodeCipher,
    private val sentRetentionDays: Int,
    private val failedRetentionDays: Int,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    fun enqueue(
        toEmail: String,
        template: EmailTemplate,
        code: String?,
        locale: String,
        now: Instant = Clock.System.now(),
    ) {
        val payload =
            EmailOutboxPayload(
                codeCiphertext = code?.let(codeCipher::encrypt),
                locale = locale,
            )
        EmailOutbox.insert {
            it[EmailOutbox.id] = Uuid.random()
            it[EmailOutbox.toEmail] = toEmail
            it[EmailOutbox.template] = template.name
            it[EmailOutbox.payload] = json.encodeToString(EmailOutboxPayload.serializer(), payload)
            it[EmailOutbox.status] = STATUS_PENDING
            it[EmailOutbox.attempts] = 0
            it[EmailOutbox.createdAt] = now.toLocalDateTime(TimeZone.UTC)
            it[EmailOutbox.nextAttemptAt] = now.toLocalDateTime(TimeZone.UTC)
        }
    }

    fun claimDue(
        now: Instant,
        limit: Int,
    ): List<OutboxMessage> {
        val nowLocal = now.toLocalDateTime(TimeZone.UTC)
        return transaction {
            EmailOutbox
                .selectAll()
                .where {
                    (EmailOutbox.status eq STATUS_PENDING) and
                        (EmailOutbox.nextAttemptAt lessEq nowLocal)
                }.orderBy(
                    EmailOutbox.nextAttemptAt to SortOrder.ASC,
                    EmailOutbox.createdAt to SortOrder.ASC,
                ).limit(limit)
                .map { row ->
                    OutboxMessage(
                        id = row[EmailOutbox.id],
                        toEmail = row[EmailOutbox.toEmail],
                        template = EmailTemplate.valueOf(row[EmailOutbox.template]),
                        payload = json.decodeFromString(EmailOutboxPayload.serializer(), row[EmailOutbox.payload]),
                        attempts = row[EmailOutbox.attempts],
                    )
                }
        }
    }

    fun decryptCode(ciphertext: String): String = codeCipher.decrypt(ciphertext)

    fun markSent(
        id: Uuid,
        now: Instant,
    ) {
        val nowLocal = now.toLocalDateTime(TimeZone.UTC)
        transaction {
            EmailOutbox.update({ EmailOutbox.id eq id }) {
                it[EmailOutbox.status] = STATUS_SENT
                it[EmailOutbox.sentAt] = nowLocal
                it[EmailOutbox.lastError] = null
            }
        }
    }

    fun markFailed(
        id: Uuid,
        error: Throwable,
        attempts: Int,
        now: Instant,
        retryDelayMillis: Long,
        maxAttempts: Int,
    ) {
        val newAttempts = attempts + 1
        val terminal = newAttempts >= maxAttempts
        val nextAttempt = now + (retryDelayMillis * newAttempts).milliseconds
        val nowLocal = now.toLocalDateTime(TimeZone.UTC)
        transaction {
            EmailOutbox.update({ EmailOutbox.id eq id }) {
                it[EmailOutbox.attempts] = newAttempts
                it[EmailOutbox.status] = if (terminal) STATUS_FAILED else STATUS_PENDING
                it[EmailOutbox.nextAttemptAt] =
                    if (terminal) {
                        nowLocal
                    } else {
                        nextAttempt.toLocalDateTime(TimeZone.UTC)
                    }
                it[EmailOutbox.lastError] = error.message.orEmpty().take(MAX_ERROR_LENGTH)
            }
        }
    }

    fun cleanupExpired(now: Instant): Int {
        val sentCutoff = (now - sentRetentionDays.days).toLocalDateTime(TimeZone.UTC)
        val failedCutoff = (now - failedRetentionDays.days).toLocalDateTime(TimeZone.UTC)
        return transaction {
            EmailOutbox.deleteWhere {
                (EmailOutbox.status eq STATUS_SENT) and (EmailOutbox.sentAt less sentCutoff)
            } +
                EmailOutbox.deleteWhere {
                    (EmailOutbox.status eq STATUS_FAILED) and (EmailOutbox.createdAt less failedCutoff)
                }
        }
    }

    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_SENT = "SENT"
        const val STATUS_FAILED = "FAILED"
        private const val MAX_ERROR_LENGTH = 500
    }
}
