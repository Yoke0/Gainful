package com.yoke.gainful.server.infra.util

import java.net.InetAddress

internal const val MAX_CLIENT_IP_LENGTH = 45

/**
 * Parses a client-supplied IP literal into a canonical form suitable for rate-limit
 * and lockout keys. Accepts IPv4, IPv6, bracketed IPv6, and optional ports; rejects
 * hostnames, wildcards, CIDR ranges, and malformed values.
 */
internal fun canonicalIpLiteral(raw: String?): String? {
    val value = unquote(raw?.trim()) ?: return null
    val host = extractHost(value) ?: return null
    return when {
        isValidIpv4(host) -> host
        host.contains(':') -> canonicalizeIpv6(host)
        else -> null
    }
}

/**
 * Canonicalizes an address that is used for matching trusted proxy peers. Unlike
 * [canonicalIpLiteral], non-IP hostnames are preserved (lowercased) so local/test
 * environments can match the peer name reported by the engine.
 */
internal fun canonicalHostAddress(raw: String?): String? {
    val value = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return canonicalIpLiteral(value) ?: value
}

private fun unquote(value: String?): String? {
    val trimmed = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val unquoted =
        if (trimmed.length >= 2 && trimmed.startsWith('"') && trimmed.endsWith('"')) {
            trimmed.substring(1, trimmed.length - 1).trim()
        } else {
            trimmed
        }
    return unquoted.takeIf { it.isNotEmpty() }
}

private fun extractHost(value: String): String? {
    if (value.startsWith('[')) {
        val end = value.indexOf(']')
        if (end <= 1) return null
        val host = value.substring(1, end)
        val rest = value.substring(end + 1)
        if (rest.isNotEmpty() && !isValidPortSuffix(rest)) return null
        return host
    }

    val colonCount = value.count { it == ':' }
    if (colonCount == 1) {
        val host = value.substringBefore(':')
        val port = value.substringAfter(':')
        if (host.isEmpty() || !isValidPort(port)) return null
        return host
    }
    return value
}

private fun isValidPortSuffix(rest: String): Boolean =
    rest.startsWith(':') && isValidPort(rest.substring(1))

private fun isValidPort(port: String): Boolean {
    if (port.length !in 1..5 || !port.all { it.isDigit() }) return false
    val parsed = port.toIntOrNull() ?: return false
    return parsed in 1..65535
}

private fun isValidIpv4(host: String): Boolean {
    val parts = host.split('.')
    if (parts.size != 4) return false
    return parts.all { part ->
        part.isNotEmpty() &&
            part.length <= 3 &&
            part.all { it.isDigit() } &&
            (part.length == 1 || !part.startsWith('0')) &&
            part.toInt() in 0..255
    }
}

private fun canonicalizeIpv6(host: String): String? {
    // Scope identifiers are local to the host interface and must not affect keys.
    val address = host.substringBefore('%').lowercase()
    if (address.isEmpty()) return null
    if (!address.all { it.isDigit() || it in 'a'..'f' || it == ':' || it == '.' }) return null
    return try {
        InetAddress.getByName(address).hostAddress.lowercase()
    } catch (_: Exception) {
        null
    }
}
