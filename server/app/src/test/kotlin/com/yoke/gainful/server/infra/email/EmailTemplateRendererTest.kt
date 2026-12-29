package com.yoke.gainful.server.infra.email

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmailTemplateRendererTest {
    private val renderer = EmailTemplateRenderer()

    @Test
    fun `registration code renders the existing copy and the branded HTML`() {
        val rendered = renderer.render(EmailTemplate.REGISTER, "123456", "zh")

        assertEquals("盈迹 · 请验证你的邮箱", rendered.subject)
        assertEquals(
            "你正在注册盈迹。输入下面的 6 位验证码，完成邮箱验证后即可创建账号。\n\n" +
                "123456\n\n" +
                "验证码 10 分钟内有效。如果这不是你本人操作，请忽略此邮件。",
            rendered.body,
        )
        assertTrue(rendered.htmlBody.contains("cid:gainful-logo"))
        assertTrue(rendered.htmlBody.contains("cid:gainful-seal"))
        assertTrue(rendered.htmlBody.contains("盈迹 · 请验证你的邮箱"))
        assertTrue(rendered.htmlBody.contains("你正在注册盈迹。输入下面的 6 位验证码，完成邮箱验证后即可创建账号。"))
        assertTrue(rendered.htmlBody.contains("验证码 10 分钟内有效。如果这不是你本人操作，请忽略此邮件。"))
        "123456".forEach { assertTrue(rendered.htmlBody.contains(">$it</div>")) }
        assertFalse(rendered.htmlBody.contains("no-reply@example.com"))
    }

    @Test
    fun `english registration uses the English copy and brand`() {
        val rendered = renderer.render(EmailTemplate.REGISTER, "123456", "en")

        assertEquals("Gainful · Verify your email", rendered.subject)
        assertEquals(
            "You are creating a Gainful account. Enter the 6-digit code below to verify your email.\n\n" +
                "123456\n\n" +
                "This code expires in 10 minutes. If you did not request it, ignore this email.",
            rendered.body,
        )
        assertTrue(rendered.htmlBody.contains("You are creating a Gainful account."))
        assertTrue(rendered.htmlBody.contains("Gainful · Verify your email"))
        assertFalse(rendered.htmlBody.contains("no-reply@example.com"))
    }

    @Test
    fun `security notice renders its exact copy and notice artwork`() {
        val rendered = renderer.render(EmailTemplate.EMAIL_CHANGED_NOTICE, null, "zh")

        assertEquals("盈迹 · 账号邮箱已修改", rendered.subject)
        assertEquals(
            "你的盈迹账号邮箱已修改，其他设备已退出登录。如果这不是你本人操作，请立即重置密码并联系支持。",
            rendered.body,
        )
        assertTrue(rendered.htmlBody.contains("cid:gainful-notice"))
        assertTrue(rendered.htmlBody.contains("你的盈迹账号邮箱已修改，其他设备已退出登录。"))
        assertFalse(rendered.htmlBody.contains("no-reply@example.com"))
    }

    @Test
    fun `all templates carry the logo and never contain a placeholder sender address`() {
        EmailTemplate.entries.forEach { template ->
            val isCode =
                template == EmailTemplate.REGISTER ||
                    template == EmailTemplate.EMAIL_CHANGE_OLD ||
                    template == EmailTemplate.EMAIL_CHANGE_NEW ||
                    template == EmailTemplate.VERIFY_EMAIL ||
                    template == EmailTemplate.RESET_PASSWORD
            val code = if (isCode) "123456" else null

            listOf("zh", "en").forEach { locale ->
                val rendered = renderer.render(template, code, locale)
                assertTrue(rendered.htmlBody.contains("cid:gainful-logo"), "$template/$locale logo")
                assertTrue(rendered.htmlBody.contains("cid:gainful-seal"), "$template/$locale seal")
                assertTrue(rendered.htmlBody.contains(rendered.subject), "$template/$locale subject")
                assertFalse(rendered.htmlBody.contains("no-reply@example.com"), "$template/$locale address")
                assertFalse(rendered.htmlBody.contains("example.com"), "$template/$locale example domain")
                assertTrue(rendered.htmlBody.contains("<html"), "$template/$locale document")
            }
        }
    }

    @Test
    fun `remote asset base replaces CID image references`() {
        val remote = EmailTemplateRenderer(assetsBaseUrl = "https://cdn.example.com/email")
        val rendered = remote.render(EmailTemplate.REGISTER, "123456", "zh")

        assertTrue(rendered.htmlBody.contains("https://cdn.example.com/email/gainful-logo.png"))
        assertTrue(rendered.htmlBody.contains("https://cdn.example.com/email/gainful-seal.png"))
        assertFalse(rendered.htmlBody.contains("cid:gainful-logo"))
    }
}
