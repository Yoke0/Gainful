package com.yoke.gainful.api.rest

object BrowserUserAgent {
    private val androidVersion = Regex("Android\\s+([0-9]+(?:\\.[0-9]+)?)")
    private val iosVersion = Regex("(?:OS|iOS)\\s+([0-9]+(?:[._][0-9]+)*)")
    private val iosToken = Regex("\\biOS\\b", RegexOption.IGNORE_CASE)

    fun browserName(userAgent: String?): String? {
        val value = userAgent?.trim().orEmpty()
        if (value.isEmpty() || !value.contains("Mozilla/", ignoreCase = true)) return null
        return when {
            value.contains("Edg/", ignoreCase = true) ||
                value.contains("EdgiOS/", ignoreCase = true) ||
                value.contains("EdgA/", ignoreCase = true) -> "Edge"

            value.contains("OPR/", ignoreCase = true) || value.contains("Opera", ignoreCase = true) -> "Opera"

            value.contains("SamsungBrowser/", ignoreCase = true) -> "Samsung Internet"

            value.contains("Firefox/", ignoreCase = true) || value.contains("FxiOS/", ignoreCase = true) -> "Firefox"

            value.contains("Chrome/", ignoreCase = true) ||
                value.contains("CriOS/", ignoreCase = true) ||
                value.contains("Chromium/", ignoreCase = true) -> "Chrome"

            value.contains("Safari/", ignoreCase = true) -> "Safari"

            else -> null
        }
    }

    fun osLabel(userAgent: String?): String? {
        val value = userAgent?.trim().orEmpty()
        if (value.isEmpty()) return null
        return when {
            value.contains("Android", ignoreCase = true) -> {
                androidVersion.find(value)?.groupValues?.getOrNull(1)?.let { "Android $it" } ?: "Android"
            }

            value.contains("iPhone", ignoreCase = true) ||
                value.contains("iPad", ignoreCase = true) ||
                iosToken.containsMatchIn(value) -> {
                iosVersion
                    .find(value)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.replace('_', '.')
                    ?.let { "iOS $it" } ?: "iOS"
            }

            value.contains("CrOS", ignoreCase = true) -> {
                "ChromeOS"
            }

            value.contains("Mac OS X", ignoreCase = true) ||
                value.contains("Macintosh", ignoreCase = true) ||
                value.contains("macOS", ignoreCase = true) -> {
                "macOS"
            }

            value.contains("Windows", ignoreCase = true) -> {
                "Windows"
            }

            value.contains("Linux", ignoreCase = true) -> {
                "Linux"
            }

            else -> {
                null
            }
        }
    }
}
