package com.yoke.gainful.server.infra.email

import com.yoke.gainful.server.infra.email.EmailMessage
import com.yoke.gainful.server.infra.email.EmailSender
import com.yoke.gainful.server.infra.email.EmailTemplateRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

data class EmailOutboxWorkerConfig(
    val pollIntervalMillis: Long,
    val retryDelayMillis: Long,
    val maxAttempts: Int,
    val batchSize: Int,
)

class EmailOutboxWorker(
    private val outboxService: EmailOutboxService,
    private val sender: EmailSender,
    private val renderer: EmailTemplateRenderer,
    private val fromAddress: String,
    private val config: EmailOutboxWorkerConfig,
    private val clock: () -> Instant = { Clock.System.now() },
) {
    private val log = LoggerFactory.getLogger(EmailOutboxWorker::class.java)

    suspend fun processDue(limit: Int = config.batchSize): Int {
        val now = clock()
        val rows = outboxService.claimDue(now, limit)
        var sent = 0
        for (row in rows) {
            try {
                val code = row.payload.codeCiphertext?.let(outboxService::decryptCode)
                val rendered = renderer.render(row.template, code, row.payload.locale)
                sender.send(
                    EmailMessage(
                        from = fromAddress,
                        to = row.toEmail,
                        subject = rendered.subject,
                        body = rendered.body,
                        htmlBody = rendered.htmlBody,
                        template = row.template,
                        locale = row.payload.locale,
                    ),
                )
                outboxService.markSent(row.id, clock())
                sent++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                outboxService.markFailed(
                    id = row.id,
                    error = e,
                    attempts = row.attempts,
                    now = clock(),
                    retryDelayMillis = config.retryDelayMillis,
                    maxAttempts = config.maxAttempts,
                )
                log.warn(
                    "Email outbox delivery failed (id={}, template={}, attempts={})",
                    row.id,
                    row.template,
                    row.attempts + 1,
                )
            }
        }
        return sent
    }

    suspend fun run() {
        while (currentCoroutineContext().isActive) {
            try {
                processDue()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("Email outbox worker iteration failed", e)
            }
            delay(config.pollIntervalMillis.milliseconds)
        }
    }
}
