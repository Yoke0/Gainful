package com.yoke.gainful.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

private data class CachedAvatar(
    val sourceUrl: String,
    val dataUrl: String,
)

@OptIn(ExperimentalEncodingApi::class)
class WebAvatarStore : AvatarStore {
    private val cache = mutableMapOf<String, CachedAvatar>()

    override fun localUri(accountId: String?, avatarUrl: String?): String? {
        val id = accountId.safeAccountId() ?: return null
        val url = avatarUrl?.takeIf { it.isNotBlank() } ?: return null
        val cached = cache[id] ?: return null
        return cached.dataUrl.takeIf { cached.sourceUrl == url }
    }

    override suspend fun save(
        accountId: String,
        avatarUrl: String,
        bytes: ByteArray,
    ): Boolean {
        val id = accountId.safeAccountId() ?: return false
        if (avatarUrl.isBlank() || bytes.isEmpty() || bytes.size > MAX_AVATAR_BYTES) return false
        cache[id] = CachedAvatar(avatarUrl, "data:image/jpeg;base64,${Base64.Default.encode(bytes)}")
        return true
    }

    override suspend fun clearAvatar(accountId: String) {
        accountId.safeAccountId()?.let(cache::remove)
    }

    override suspend fun deleteAccount(accountId: String) {
        accountId.safeAccountId()?.let(cache::remove)
    }
}

internal val sharedWebAvatarStore = WebAvatarStore()

@Composable
actual fun rememberAvatarStore(): AvatarStore = remember { sharedWebAvatarStore }

internal actual fun fileUri(path: String): String = path
