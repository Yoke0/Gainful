package com.yoke.gainful.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage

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
    fallback: @Composable () -> Unit,
) {
    Box(modifier = modifier.size(size).clip(CircleShape)) {
        fallback()
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarModel(avatarUrl),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}
