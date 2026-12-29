package com.yoke.gainful.server.infra.email

/**
 * Renders the visual email body used by both the plain-text fallback and the
 * multipart HTML message. The copy itself still comes from [EmailTemplateRenderer];
 * this class only adds the shared Gainful layout and brand assets.
 */
class EmailHtmlRenderer(
    private val assetsBaseUrl: String = "",
) {
    fun renderCode(
        subject: String,
        intro: String,
        code: String,
        note: String,
        english: Boolean,
    ): String {
        val brand = brand(english)
        val digits = code.map { digitCell(it.toString()) }.joinToString("")
        val content =
            buildString {
                append(subjectRow(subject))
                append(introRow(intro))
                append(
                    """
                    <tr>
                      <td align="center" style="padding:26px 40px 0 40px;">
                        <table role="presentation" cellpadding="0" cellspacing="0" border="0" style="border-collapse:separate;">
                          <tr>$digits</tr>
                        </table>
                      </td>
                    </tr>
                    """.trimIndent(),
                )
                append(noteRow(note))
            }
        return document(subject, content, brand, english)
    }

    fun renderNotice(
        subject: String,
        body: String,
        english: Boolean,
    ): String {
        val brand = brand(english)
        val content =
            buildString {
                append(subjectRow(subject))
                append(
                    """
                    <tr>
                      <td style="padding:28px 40px 0 40px;">
                        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="width:100%;background-color:#141C2B;border:1px solid #3A3423;border-radius:18px;border-collapse:separate;">
                          <tr>
                            <td width="46" valign="middle" style="width:46px;padding:18px 0 18px 18px;">
                              <img src="${imageSource(
                        NOTICE_CONTENT_ID,
                        "gainful-notice.png",
                    )}" width="46" height="46" alt="" style="display:block;border:0;border-radius:23px;">
                            </td>
                            <td valign="middle" style="padding:18px 20px 18px 14px;font-family:$SANS;font-size:15px;line-height:1.9;color:#E1E6F1;">${escapeHtml(
                        body,
                    )}</td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                    """.trimIndent(),
                )
            }
        return document(subject, content, brand, english)
    }

    private fun document(
        subject: String,
        content: String,
        brand: Brand,
        english: Boolean,
    ): String =
        """<!doctype html>
<html lang="${if (english) "en" else "zh-CN"}">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width,initial-scale=1">
  <meta name="color-scheme" content="dark">
  <title>${escapeHtml(subject)}</title>
</head>
<body style="margin:0;padding:0;background-color:#070B15;color:#EEF0F5;">
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="width:100%;background-color:#070B15;">
    <tr>
      <td align="center" style="padding:32px 16px;">
        <table role="presentation" width="640" cellpadding="0" cellspacing="0" border="0" style="width:100%;max-width:640px;background-color:#0D1525;border:1px solid #2E2A20;border-radius:24px;border-collapse:separate;">
          <tr>
            <td style="padding:36px 40px 0 40px;">
              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="width:100%;">
                <tr>
                  <td width="44" valign="middle" style="width:44px;">
                    <img src="${imageSource(
            LOGO_CONTENT_ID,
            "gainful-logo.png",
        )}" width="44" height="44" alt="Gainful" style="display:block;border:0;border-radius:12px;">
                  </td>
                  <td valign="middle" style="padding-left:12px;">
                    <div style="font-family:$SERIF;font-size:21px;line-height:1.1;letter-spacing:1px;color:#F5EBD3;">${escapeHtml(
            brand.name,
        )}</div>
                    <div style="padding-top:3px;font-family:$SANS;font-size:8px;line-height:1.2;letter-spacing:3px;font-weight:700;color:#8F99B3;">${escapeHtml(
            brand.sub,
        )}</div>
                  </td>
                  <td width="31" valign="middle" align="right" style="width:31px;">
                    <img src="${imageSource(
            SEAL_CONTENT_ID,
            "gainful-seal.png",
        )}" width="31" height="31" alt="" style="display:block;border:0;border-radius:16px;">
                  </td>
                </tr>
              </table>
              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="width:100%;">
                <tr>
                  <td style="padding-top:22px;"><div style="height:1px;line-height:1px;font-size:0;background-color:#3A3423;">&nbsp;</div></td>
                </tr>
              </table>
            </td>
          </tr>
          $content
          <tr>
            <td style="padding:32px 40px 28px 40px;">
              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="width:100%;border-top:1px solid #1E293B;">
                <tr>
                  <td style="padding-top:20px;">
                    <img src="${imageSource(
            LOGO_CONTENT_ID,
            "gainful-logo.png",
        )}" width="22" height="22" alt="" style="display:inline-block;vertical-align:middle;border:0;border-radius:6px;">
                    <span style="padding-left:8px;font-family:$SANS;font-size:9px;line-height:1.3;letter-spacing:2px;font-weight:700;color:#8F99B3;vertical-align:middle;">${escapeHtml(
            brand.footer,
        )}</span>
                  </td>
                </tr>
              </table>
            </td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>"""

    private fun subjectRow(subject: String): String =
        """
        <tr>
          <td style="padding:28px 40px 0 40px;">
            <h1 style="margin:0;font-family:$SERIF;font-size:28px;line-height:1.35;font-weight:600;letter-spacing:0.3px;color:#F8F0DC;">${escapeHtml(
            subject,
        )}</h1>
          </td>
        </tr>
        """.trimIndent()

    private fun introRow(intro: String): String =
        """
        <tr>
          <td style="padding:18px 40px 0 40px;">
            <p style="margin:0;font-family:$SANS;font-size:15px;line-height:1.9;color:#DCE2EE;">${escapeHtml(intro)}</p>
          </td>
        </tr>
        """.trimIndent()

    private fun digitCell(digit: String): String =
        """
        <td style="padding:0 4px;">
          <div style="width:48px;height:60px;line-height:60px;text-align:center;background-color:#1B2334;border:1px solid #4A4128;border-radius:14px;font-family:$MONO;font-size:26px;font-weight:600;color:#F3DFAC;">${escapeHtml(
            digit,
        )}</div>
        </td>
        """.trimIndent()

    private fun noteRow(note: String): String =
        """
        <tr>
          <td style="padding:22px 40px 0 40px;">
            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="width:100%;">
              <tr>
                <td width="2" bgcolor="#C8A34E" style="width:2px;background-color:#C8A34E;"></td>
                <td style="padding-left:12px;font-family:$SANS;font-size:12px;line-height:1.8;color:#8E9AB3;">${escapeHtml(note)}</td>
              </tr>
            </table>
          </td>
        </tr>
        """.trimIndent()

    private fun brand(english: Boolean): Brand =
        if (english) {
            Brand(name = "Gainful", sub = "MAIL", footer = "Gainful · MAIL")
        } else {
            Brand(name = "盈迹", sub = "GAINFUL", footer = "盈迹 · GAINFUL")
        }

    private fun imageSource(
        contentId: String,
        fileName: String,
    ): String = if (assetsBaseUrl.isBlank()) "cid:$contentId" else "$assetsBaseUrl/$fileName"

    private fun escapeHtml(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

    private data class Brand(
        val name: String,
        val sub: String,
        val footer: String,
    )

    companion object {
        const val LOGO_CONTENT_ID = "gainful-logo"
        const val SEAL_CONTENT_ID = "gainful-seal"
        const val NOTICE_CONTENT_ID = "gainful-notice"

        private const val SANS =
            "-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,'PingFang SC','Microsoft YaHei',Arial,sans-serif"
        private const val SERIF = "Georgia,'Times New Roman','Songti SC','STSong',serif"
        private const val MONO = "'SFMono-Regular',Menlo,Consolas,'Liberation Mono',monospace"
    }
}
