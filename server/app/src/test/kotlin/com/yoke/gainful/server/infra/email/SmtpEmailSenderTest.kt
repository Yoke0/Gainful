package com.yoke.gainful.server.infra.email

import com.yoke.gainful.server.infra.config.SmtpConfig
import com.yoke.gainful.server.infra.config.SmtpSecurity
import jakarta.mail.Message
import jakarta.mail.Session
import jakarta.mail.internet.MimeBodyPart
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import kotlinx.coroutines.runBlocking
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmtpEmailSenderTest {
    @Test
    fun `session properties enable implicit TLS and verify the server identity`() {
        val properties = SmtpEmailSender.sessionProperties(config(SmtpSecurity.SSL))

        assertEquals("smtp.test.com", properties["mail.smtp.host"])
        assertEquals("465", properties["mail.smtp.port"])
        assertEquals("true", properties["mail.smtp.auth"])
        assertEquals("true", properties["mail.smtp.ssl.enable"])
        assertEquals("true", properties["mail.smtp.ssl.checkserveridentity"])
        assertNull(properties["mail.smtp.starttls.enable"])
        assertEquals("10000", properties["mail.smtp.connectiontimeout"])
        assertEquals("30000", properties["mail.smtp.timeout"])
        assertEquals("30000", properties["mail.smtp.writetimeout"])
    }

    @Test
    fun `session properties enable required STARTTLS`() {
        val properties = SmtpEmailSender.sessionProperties(config(SmtpSecurity.STARTTLS))

        assertEquals("true", properties["mail.smtp.starttls.enable"])
        assertEquals("true", properties["mail.smtp.starttls.required"])
        assertEquals("true", properties["mail.smtp.ssl.checkserveridentity"])
        assertNull(properties["mail.smtp.ssl.enable"])
    }

    @Test
    fun `session properties leave transport unencrypted when security is none`() {
        val properties = SmtpEmailSender.sessionProperties(config(SmtpSecurity.NONE))

        assertNull(properties["mail.smtp.ssl.enable"])
        assertNull(properties["mail.smtp.starttls.enable"])
        assertNull(properties["mail.smtp.starttls.required"])
    }

    @Test
    fun `config string representation redacts the password`() {
        val rendered = config(SmtpSecurity.SSL).toString()

        assertTrue(rendered.contains("password=***"))
        assertFalse(rendered.contains("password=password"))
    }

    @Test
    fun `sender builds a text and HTML message with inline brand assets`() {
        var sent: MimeMessage? = null
        val rendered = EmailTemplateRenderer().render(EmailTemplate.REGISTER, "123456", "zh")
        val sender =
            SmtpEmailSender(
                config = config(SmtpSecurity.SSL),
                sessionFactory = { Session.getInstance(Properties()) },
                transport = { _, message -> sent = message },
            )

        runBlocking {
            sender.send(
                EmailMessage(
                    from = "no-reply@test.com",
                    to = "user@test.com",
                    subject = rendered.subject,
                    body = rendered.body,
                    htmlBody = rendered.htmlBody,
                    template = EmailTemplate.REGISTER,
                    locale = "zh",
                ),
            )
        }

        val message = assertNotNull(sent)
        assertEquals("no-reply@test.com", message.from.single().toString())
        assertEquals("user@test.com", message.getRecipients(Message.RecipientType.TO).single().toString())
        assertEquals("盈迹 · 请验证你的邮箱", message.subject)

        val alternative = message.content as MimeMultipart
        assertEquals("alternative", alternative.contentType.substringAfter("multipart/").substringBefore(";"))
        val textPart = alternative.getBodyPart(0) as MimeBodyPart
        assertTrue((textPart.content as String).contains("123456"))

        val relatedPart = alternative.getBodyPart(1) as MimeBodyPart
        val related = relatedPart.content as MimeMultipart
        val html = (related.getBodyPart(0) as MimeBodyPart).content as String
        assertTrue(html.contains("cid:gainful-logo"))
        assertTrue(html.contains("cid:gainful-seal"))
        assertTrue(html.contains("盈迹 · 请验证你的邮箱"))
        "123456".forEach { assertTrue(html.contains(">$it</div>")) }
        assertFalse(html.contains("no-reply@example.com"))

        assertEquals(3, related.count)
        val logo = related.getBodyPart(1) as MimeBodyPart
        assertEquals("<gainful-logo>", logo.contentID)
        assertEquals("gainful-logo", logo.getHeader("X-Attachment-Id")?.firstOrNull())
        assertEquals("image/png", logo.contentType.substringBefore(";"))
        assertEquals("inline", logo.disposition?.substringBefore(";"))
        assertTrue(logo.content is ByteArray)
    }

    @Test
    fun `sender rejects multiple recipients before transport`() {
        var transportCalls = 0
        val rendered = EmailTemplateRenderer().render(EmailTemplate.REGISTER, "123456", "zh")
        val sender =
            SmtpEmailSender(
                config = config(SmtpSecurity.SSL),
                sessionFactory = { Session.getInstance(Properties()) },
                transport = { _, _ -> transportCalls++ },
            )

        assertFailsWith<IllegalArgumentException> {
            runBlocking {
                sender.send(
                    EmailMessage(
                        from = "no-reply@test.com",
                        to = "first@test.com,second@test.com",
                        subject = rendered.subject,
                        body = rendered.body,
                        htmlBody = rendered.htmlBody,
                        template = EmailTemplate.REGISTER,
                        locale = "zh",
                    ),
                )
            }
        }
        assertEquals(0, transportCalls)
    }

    private fun config(security: SmtpSecurity) =
        SmtpConfig(
            host = "smtp.test.com",
            port = 465,
            username = "user",
            password = "password",
            security = security,
            connectionTimeoutMillis = 10_000,
            timeoutMillis = 30_000,
            writeTimeoutMillis = 30_000,
        )
}
