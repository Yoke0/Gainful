package com.yoke.gainful.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.yoke.gainful.file.rememberAvatarStore

/**
 * Circular user avatar backed by Coil. The [fallback] stays visible while the image loads or
 * when no image is available, so callers can show initials without a blank frame.
 */
@Composable
fun UserAvatar(
    avatarUrl: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    accountId: String? = null,
    fallback: @Composable () -> Unit,
) {
    val avatarStore = rememberAvatarStore()
    val model =
        remember(avatarUrl, accountId, avatarStore) {
            avatarUrl?.takeIf { it.isNotBlank() }?.let { avatarModel(it, accountId, avatarStore) }
        }
    Box(modifier = modifier.size(size).clip(CircleShape)) {
        fallback()
        if (!model.isNullOrBlank()) {
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}
