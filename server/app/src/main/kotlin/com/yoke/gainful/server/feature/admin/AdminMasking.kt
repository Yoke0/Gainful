package com.yoke.gainful.server.feature.admin

import com.yoke.gainful.server.infra.util.EmailMasking

object AdminMasking {
    private val controlCharacters = Regex("\\p{Cntrl}")
    private val emailPattern = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val ipv4Pattern = Regex("\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b")

    fun maskEmail(email: String?): String = email?.takeIf { it.isNotBlank() }?.let(EmailMasking::mask) ?: "••••"

    fun maskIp(raw: String?): String? {
        val value = raw?.trim().orEmpty().trim('[', ']').substringBefore('%')
        if (value.isEmpty()) return null
        val ipv4 = ipv4Parts(value)
        if (ipv4 != null) return "${ipv4[0]}.${ipv4[1]}.*.*"
        if (value.contains(':')) {
            val mappedIpv4 = ipv4Parts(value.substringAfterLast(':'))
            if (mappedIpv4 != null) return "${mappedIpv4[0]}.${mappedIpv4[1]}.*.*"
            val groups = value.split(':').filter { it.isNotEmpty() }
            return if (groups.size >= 2) "${groups[0]}:${groups[1]}:*" else "***"
        }
        return "***"
    }

    private fun ipv4Parts(value: String): List<String>? {
        val parts = value.split('.')
        return parts.takeIf { groups ->
            groups.size == 4 && groups.all { part -> part.isNotEmpty() && part.all { it.isDigit() } }
        }
    }

    fun sanitizeError(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned =
            raw
                .replace(controlCharacters, " ")
                .replace(emailPattern) { match -> maskEmail(match.value) }
                .replace(ipv4Pattern) { match -> maskIp(match.value) ?: "***" }
                .replace(Regex("\\s+"), " ")
                .trim()
        return cleaned.take(200).ifEmpty { null }
    }
}
