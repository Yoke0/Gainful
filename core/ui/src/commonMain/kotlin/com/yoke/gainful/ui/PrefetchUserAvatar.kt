package com.yoke.gainful.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest

/**
 * Warms Coil's disk cache for the active profile avatar. This keeps recent-account avatars
 * available when the login screen is shown offline after logout or session expiry.
 */
@Composable
fun PrefetchUserAvatar(avatarUrl: String?) {
    if (avatarUrl.isNullOrBlank()) return
    val context = LocalPlatformContext.current
    LaunchedEffect(avatarUrl) {
        val request =
            ImageRequest.Builder(context)
                .data(avatarModel(avatarUrl))
                .build()
        SingletonImageLoader.get(context).enqueue(request)
    }
}
