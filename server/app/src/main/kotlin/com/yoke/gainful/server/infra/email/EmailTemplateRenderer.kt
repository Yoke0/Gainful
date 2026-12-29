package com.yoke.gainful.server.infra.email

data class RenderedEmail(
    val subject: String,
    val body: String,
    val htmlBody: String,
)

class EmailTemplateRenderer(
    assetsBaseUrl: String = "",
    private val htmlRenderer: EmailHtmlRenderer = EmailHtmlRenderer(assetsBaseUrl),
) {
    fun render(
        template: EmailTemplate,
        code: String?,
        locale: String,
    ): RenderedEmail {
        val english = locale.startsWith("en", ignoreCase = true)
        return when (template) {
            EmailTemplate.REGISTER -> {
                codeEmail(
                    template,
                    code,
                    english,
                    "盈迹 · 请验证你的邮箱",
                    "Gainful · Verify your email",
                    "你正在注册盈迹。输入下面的 6 位验证码，完成邮箱验证后即可创建账号。",
                    "You are creating a Gainful account. Enter the 6-digit code below to verify your email.",
                    "验证码 10 分钟内有效。如果这不是你本人操作，请忽略此邮件。",
                    "This code expires in 10 minutes. If you did not request it, ignore this email.",
                )
            }

            EmailTemplate.EMAIL_CHANGE_OLD -> {
                codeEmail(
                    template,
                    code,
                    english,
                    "盈迹 · 确认修改邮箱",
                    "Gainful · Confirm email change",
                    "你正在申请修改盈迹账号的邮箱。请先输入下面的验证码，确认是你本人操作。",
                    "You requested an email change for your Gainful account. Enter the 6-digit code below to confirm it is you.",
                    "验证码 10 分钟内有效。如果这不是你本人操作，请立即修改密码。",
                    "This code expires in 10 minutes. If you did not request it, change your password immediately.",
                )
            }

            EmailTemplate.EMAIL_CHANGE_NEW -> {
                codeEmail(
                    template,
                    code,
                    english,
                    "盈迹 · 验证新邮箱",
                    "Gainful · Verify your new email",
                    "你正在把盈迹账号的邮箱修改为这个地址。输入下面的验证码，完成新邮箱验证。",
                    "You are changing your Gainful account email to this address. Enter the 6-digit code below to verify it.",
                    "验证码 10 分钟内有效。如果这不是你本人操作，请忽略此邮件。",
                    "This code expires in 10 minutes. If you did not request it, ignore this email.",
                )
            }

            EmailTemplate.VERIFY_EMAIL -> {
                codeEmail(
                    template,
                    code,
                    english,
                    "盈迹 · 验证你的邮箱",
                    "Gainful · Verify your email",
                    "请验证你的盈迹账号邮箱。输入下面的 6 位验证码。",
                    "Please verify your Gainful account email. Enter the 6-digit code below.",
                    "验证码 10 分钟内有效。如果这不是你本人操作，请忽略此邮件。",
                    "This code expires in 10 minutes. If you did not request it, ignore this email.",
                )
            }

            EmailTemplate.RESET_PASSWORD -> {
                codeEmail(
                    template,
                    code,
                    english,
                    "盈迹 · 重置密码验证码",
                    "Gainful · Password reset code",
                    "我们收到了重置盈迹账号密码的请求。输入下面的验证码，继续设置新密码。",
                    "We received a request to reset your Gainful account password. Enter the 6-digit code below to continue.",
                    "验证码 10 分钟内有效。如果这不是你本人操作，请忽略此邮件。",
                    "This code expires in 10 minutes. If you did not request it, ignore this email.",
                )
            }

            EmailTemplate.EMAIL_CHANGED_NOTICE -> {
                notice(
                    english,
                    "盈迹 · 账号邮箱已修改",
                    "Gainful · Email changed",
                    "你的盈迹账号邮箱已修改，其他设备已退出登录。如果这不是你本人操作，请立即重置密码并联系支持。",
                    "Your Gainful account email was changed and other devices were signed out. If this was not you, reset your password immediately and contact support.",
                )
            }

            EmailTemplate.PASSWORD_CHANGED_NOTICE -> {
                notice(
                    english,
                    "盈迹 · 账号密码已修改",
                    "Gainful · Password changed",
                    "你的盈迹账号密码已修改，其他设备已退出登录，当前设备保持登录。如果这不是你本人操作，请立即重置密码并联系支持。",
                    "Your Gainful account password was changed and other devices were signed out. If this was not you, reset your password immediately and contact support.",
                )
            }

            EmailTemplate.PASSWORD_RESET_NOTICE -> {
                notice(
                    english,
                    "盈迹 · 密码已重置",
                    "Gainful · Password reset",
                    "你的盈迹账号密码已重置，所有设备已退出登录。请使用新密码重新登录。如果这不是你本人操作，请立即联系支持。",
                    "Your Gainful account password was reset and all devices were signed out. Sign in with your new password. If this was not you, contact support immediately.",
                )
            }
        }
    }

    private fun codeEmail(
        template: EmailTemplate,
        code: String?,
        english: Boolean,
        zhSubject: String,
        enSubject: String,
        zhIntro: String,
        enIntro: String,
        zhNote: String,
        enNote: String,
    ): RenderedEmail {
        val actualCode = checkNotNull(code) { "Code is required for template $template" }
        val subject = if (english) enSubject else zhSubject
        val intro = if (english) enIntro else zhIntro
        val note = if (english) enNote else zhNote
        return RenderedEmail(
            subject = subject,
            body = "$intro\n\n$actualCode\n\n$note",
            htmlBody = htmlRenderer.renderCode(subject, intro, actualCode, note, english),
        )
    }

    private fun notice(
        english: Boolean,
        zhSubject: String,
        enSubject: String,
        zhBody: String,
        enBody: String,
    ): RenderedEmail {
        val subject = if (english) enSubject else zhSubject
        val body = if (english) enBody else zhBody
        return RenderedEmail(
            subject = subject,
            body = body,
            htmlBody = htmlRenderer.renderNotice(subject, body, english),
        )
    }
}
