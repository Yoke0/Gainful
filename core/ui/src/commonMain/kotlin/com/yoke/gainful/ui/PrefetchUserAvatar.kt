package com.yoke.gainful.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.yoke.gainful.file.rememberAvatarStore

/**
 * Warms Coil's disk cache for the active profile avatar. This keeps recent-account avatars
 * available when the login screen is shown offline after logout or session expiry.
 */
@Composable
fun PrefetchUserAvatar(
    avatarUrl: String?,
    accountId: String? = null,
) {
    if (avatarUrl.isNullOrBlank()) return
    val context = LocalPlatformContext.current
    val avatarStore = rememberAvatarStore()
    LaunchedEffect(avatarUrl, accountId) {
        val request =
            ImageRequest.Builder(context)
                .data(avatarModel(avatarUrl, accountId, avatarStore))
                .build()
        SingletonImageLoader.get(context).enqueue(request)
    }
}
