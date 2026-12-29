package com.yoke.gainful.server.feature.account

internal const val AVATAR_PURPOSE = "avatar"
internal const val AVATAR_URL_PREFIX = "/avatars/"

internal fun avatarStorageKey(url: String?): String? {
    if (url == null || !url.startsWith(AVATAR_URL_PREFIX)) return null
    val key = url.removePrefix(AVATAR_URL_PREFIX)
    if (
        key.isBlank() ||
        key == "." ||
        key == ".." ||
        key.contains('/') ||
        key.contains('\\')
    ) {
        return null
    }
    return key
}

internal fun avatarUrl(key: String): String = "$AVATAR_URL_PREFIX$key"
