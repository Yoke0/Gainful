package com.yoke.gainful.server.infra.email

import com.yoke.gainful.server.infra.util.EmailMasking
import org.slf4j.LoggerFactory

enum class EmailTemplate {
    REGISTER,
    EMAIL_CHANGE_OLD,
    EMAIL_CHANGE_NEW,
    VERIFY_EMAIL,
    RESET_PASSWORD,
    EMAIL_CHANGED_NOTICE,
    PASSWORD_CHANGED_NOTICE,
    PASSWORD_RESET_NOTICE,
}

data class EmailMessage(
    val from: String,
    val to: String,
    val subject: String,
    val body: String,
    val htmlBody: String,
    val template: EmailTemplate,
    val locale: String,
)

fun interface EmailSender {
    suspend fun send(message: EmailMessage)
}

/**
 * Local development sender. It logs the rendered message (including the code)
 * only when [includeBody] is enabled. Production can select [SmtpEmailSender]
 * through `email.provider=smtp`.
 */
class LoggingEmailSender(
    private val includeBody: Boolean = false,
) : EmailSender {
    private val log = LoggerFactory.getLogger(LoggingEmailSender::class.java)

    override suspend fun send(message: EmailMessage) {
        if (includeBody) {
            log.info(
                "Email [template={}, from={}, to={}, subject={}] {}",
                message.template,
                message.from,
                message.to,
                message.subject,
                message.body,
            )
        } else {
            log.info(
                "Email [template={}, from={}, to={}, subject={}] (body redacted)",
                message.template,
                message.from,
                EmailMasking.mask(message.to),
                message.subject,
            )
        }
    }
}
