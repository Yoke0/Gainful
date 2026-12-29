package com.yoke.gainful.server.infra.email

import com.yoke.gainful.server.RecordingEmailSender
import com.yoke.gainful.server.TEST_JWT_SECRET
import com.yoke.gainful.server.infra.database.EmailOutbox
import com.yoke.gainful.server.infra.email.EmailSender
import com.yoke.gainful.server.infra.email.EmailTemplate
import com.yoke.gainful.server.infra.email.EmailTemplateRenderer
import com.yoke.gainful.server.infra.util.CodeCipher
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

class EmailOutboxWorkerTest {
    private lateinit var database: Database
    private lateinit var outboxService: EmailOutboxService
    private var now: Instant = Instant.parse("2026-01-01T00:00:00Z")

    @BeforeTest
    fun setup() {
        now = Instant.parse("2026-01-01T00:00:00Z")
        database = Database.connect("jdbc:h2:mem:outbox_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(EmailOutbox)
        }
        outboxService =
            EmailOutboxService(
                codeCipher = CodeCipher(TEST_JWT_SECRET),
                sentRetentionDays = 7,
                failedRetentionDays = 30,
            )
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(EmailOutbox)
        }
    }

    private fun worker(sender: EmailSender) =
        EmailOutboxWorker(
            outboxService = outboxService,
            sender = sender,
            renderer = EmailTemplateRenderer(),
            fromAddress = "noreply@test.com",
            config =
                EmailOutboxWorkerConfig(
                    pollIntervalMillis = 1_000,
                    retryDelayMillis = 1_000,
                    maxAttempts = 2,
                    batchSize = 20,
                ),
            clock = { now },
        )

    @Test
    fun `worker sends due email and marks the outbox row sent`() {
        transaction(database) {
            outboxService.enqueue(
                toEmail = "user@test.com",
                template = EmailTemplate.REGISTER,
                code = "123456",
                locale = "zh",
                now = now,
            )
        }
        val sender = RecordingEmailSender()
        val sent = runBlocking { worker(sender).processDue() }

        assertEquals(1, sent)
        assertEquals(1, sender.messages.size)
        assertEquals("user@test.com", sender.messages.single().to)
        assertEquals("noreply@test.com", sender.messages.single().from)
        assertTrue(sender.messages.single().body.contains("123456"))
        assertTrue(sender.messages.single().htmlBody.contains("cid:gainful-logo"))
        assertTrue(sender.messages.single().htmlBody.contains(">1</div>"))
        transaction(database) {
            val row = EmailOutbox.selectAll().single()
            assertEquals(EmailOutboxService.STATUS_SENT, row[EmailOutbox.status])
            assertNotNull(row[EmailOutbox.sentAt])
        }
    }

    @Test
    fun `worker retries a failed send and succeeds on the next attempt`() {
        transaction(database) {
            outboxService.enqueue(
                toEmail = "user@test.com",
                template = EmailTemplate.PASSWORD_CHANGED_NOTICE,
                code = null,
                locale = "en",
                now = now,
            )
        }
        var failing = true
        val sender =
            EmailSender { message ->
                if (failing) error("smtp down")
                RecordingEmailSender().also { it.messages += message }
            }
        val first = runBlocking { worker(sender).processDue() }
        assertEquals(0, first)
        transaction(database) {
            val row = EmailOutbox.selectAll().single()
            assertEquals(EmailOutboxService.STATUS_PENDING, row[EmailOutbox.status])
            assertEquals(1, row[EmailOutbox.attempts])
            assertTrue(row[EmailOutbox.lastError]?.contains("smtp down") == true)
        }

        failing = false
        now += 2.seconds
        val second = runBlocking { worker(sender).processDue() }
        assertEquals(1, second)
        transaction(database) {
            val row = EmailOutbox.selectAll().single()
            assertEquals(EmailOutboxService.STATUS_SENT, row[EmailOutbox.status])
            assertNotNull(row[EmailOutbox.sentAt])
        }
    }

    @Test
    fun `cleanup removes old sent outbox rows`() {
        transaction(database) {
            outboxService.enqueue(
                toEmail = "user@test.com",
                template = EmailTemplate.PASSWORD_CHANGED_NOTICE,
                code = null,
                locale = "en",
                now = now,
            )
        }
        val id =
            transaction(database) {
                EmailOutbox.selectAll().single()[EmailOutbox.id]
            }
        outboxService.markSent(id, now)
        now += 8.days

        outboxService.cleanupExpired(now)

        transaction(database) {
            assertEquals(0, EmailOutbox.selectAll().count().toInt())
        }
    }
}
