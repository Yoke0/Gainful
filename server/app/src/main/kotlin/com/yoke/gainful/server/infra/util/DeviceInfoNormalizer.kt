package com.yoke.gainful.server.infra.util

import com.yoke.gainful.api.rest.DeviceInfo
import kotlin.uuid.Uuid

object DeviceInfoNormalizer {
    private const val MAX_MODEL_LENGTH = 64
    private const val MAX_OS_VERSION_LENGTH = 32
    private const val MAX_APP_VERSION_LENGTH = 32
    private const val MAX_LEGACY_USER_AGENT_LENGTH = 500
    private val allowedPlatforms = setOf("android", "ios", "macos", "windows", "linux", "web", "other")
    private val whitespace = Regex("\\s+")

    fun normalize(device: DeviceInfo?): DeviceInfo? {
        if (device == null) return null

        val normalized =
            DeviceInfo(
                installationId =
                    device.installationId
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { value -> runCatching { Uuid.parse(value).toString() }.getOrNull() },
                platform = normalizePlatform(device.platform),
                model = normalizeText(device.model, MAX_MODEL_LENGTH),
                osVersion = normalizeText(device.osVersion, MAX_OS_VERSION_LENGTH),
                appVersion = normalizeText(device.appVersion, MAX_APP_VERSION_LENGTH),
            )
        return normalized.takeUnless {
            it.installationId == null &&
                it.platform == null &&
                it.model == null &&
                it.osVersion == null &&
                it.appVersion == null
        }
    }

    fun normalizeUserAgent(userAgent: String?): String? =
        userAgent
            ?.filterNot { it.isISOControl() }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(MAX_LEGACY_USER_AGENT_LENGTH)

    private fun normalizePlatform(value: String?): String? {
        val normalized = value?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return if (normalized in allowedPlatforms) normalized else "other"
    }

    private fun normalizeText(
        value: String?,
        maxLength: Int,
    ): String? =
        value
            ?.filterNot { it.isISOControl() }
            ?.trim()
            ?.replace(whitespace, " ")
            ?.takeIf { it.isNotEmpty() }
            ?.take(maxLength)
}
