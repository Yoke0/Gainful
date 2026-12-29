package com.yoke.gainful.server.infra.email

import com.yoke.gainful.server.infra.config.SmtpConfig
import com.yoke.gainful.server.infra.config.SmtpSecurity
import jakarta.mail.Message
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.Transport
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeBodyPart
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Properties

/**
 * Sends outbox emails through an SMTP server using Jakarta Mail.
 *
 * The sender always authenticates because [SmtpConfig] requires credentials for the
 * `smtp` provider. TLS certificate and hostname verification stay enabled; the
 * connection is either implicit TLS (`ssl`) or STARTTLS (`starttls`).
 */
class SmtpEmailSender(
    private val config: SmtpConfig,
    private val sessionFactory: () -> Session = { Session.getInstance(sessionProperties(config)) },
    private val transport: (Session, MimeMessage) -> Unit = { _, message ->
        Transport.send(message, config.username, config.password)
    },
) : EmailSender {
    override suspend fun send(message: EmailMessage) {
        withContext(Dispatchers.IO) {
            val session = sessionFactory()
            val mime =
                MimeMessage(session).apply {
                    setFrom(InternetAddress(message.from, true))
                    val recipients = InternetAddress.parse(message.to, true)
                    require(recipients.size == 1) { "Email recipient must be a single address" }
                    require(recipients.single().address.equals(message.to, ignoreCase = true)) {
                        "Email recipient is invalid"
                    }
                    setRecipients(Message.RecipientType.TO, recipients)
                    setSubject(message.subject, "UTF-8")
                    setContent(buildContent(message))
                    saveChanges()
                }
            transport(session, mime)
        }
    }

    private fun buildContent(message: EmailMessage): MimeMultipart {
        val alternative = MimeMultipart("alternative")
        val textPart =
            MimeBodyPart().apply {
                setText(message.body, "UTF-8")
            }
        alternative.addBodyPart(textPart)

        if (message.htmlBody.isNotBlank()) {
            val related = MimeMultipart("related")
            val htmlPart =
                MimeBodyPart().apply {
                    setContent(message.htmlBody, "text/html; charset=UTF-8")
                }
            related.addBodyPart(htmlPart)
            listOf(
                Triple(EmailHtmlRenderer.LOGO_CONTENT_ID, "gainful-logo.png", "/email/gainful-logo.png"),
                Triple(EmailHtmlRenderer.SEAL_CONTENT_ID, "gainful-seal.png", "/email/gainful-seal.png"),
                Triple(EmailHtmlRenderer.NOTICE_CONTENT_ID, "gainful-notice.png", "/email/gainful-notice.png"),
            ).filter { (contentId, _, _) -> message.htmlBody.contains("cid:$contentId") }
                .forEach { (contentId, fileName, resourcePath) ->
                    related.addBodyPart(inlineImage(contentId, fileName, resourcePath))
                }
            val relatedPart =
                MimeBodyPart().apply {
                    setContent(related)
                }
            alternative.addBodyPart(relatedPart)
        }
        return alternative
    }

    private fun inlineImage(
        contentId: String,
        fileName: String,
        resourcePath: String,
    ): MimeBodyPart =
        MimeBodyPart().apply {
            setContent(loadResource(resourcePath), "image/png")
            setContentID("<$contentId>")
            setHeader("X-Attachment-Id", contentId)
            setFileName(fileName)
            setDisposition(Part.INLINE)
        }

    private fun loadResource(path: String): ByteArray =
        checkNotNull(javaClass.getResourceAsStream(path)) { "Missing email asset $path" }.use { it.readBytes() }

    companion object {
        internal fun sessionProperties(config: SmtpConfig): Properties =
            Properties().apply {
                put("mail.smtp.host", config.host)
                put("mail.smtp.port", config.port.toString())
                put("mail.smtp.auth", "true")
                put("mail.smtp.connectiontimeout", config.connectionTimeoutMillis.toString())
                put("mail.smtp.timeout", config.timeoutMillis.toString())
                put("mail.smtp.writetimeout", config.writeTimeoutMillis.toString())
                when (config.security) {
                    SmtpSecurity.SSL -> {
                        put("mail.smtp.ssl.enable", "true")
                        put("mail.smtp.ssl.checkserveridentity", "true")
                    }

                    SmtpSecurity.STARTTLS -> {
                        put("mail.smtp.starttls.enable", "true")
                        put("mail.smtp.starttls.required", "true")
                        put("mail.smtp.ssl.checkserveridentity", "true")
                    }

                    SmtpSecurity.NONE -> {
                    }
                }
            }
    }
}
