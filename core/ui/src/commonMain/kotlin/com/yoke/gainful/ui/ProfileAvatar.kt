package com.yoke.gainful.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.yoke.gainful.common.serverBaseUrl
import com.yoke.gainful.file.AvatarStore
import com.yoke.gainful.file.rememberAvatarStore
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.ic_avatar_placeholder
import org.jetbrains.compose.resources.painterResource

@Composable
fun ProfileAvatar(
    avatarUrl: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    accountId: String? = null,
) {
    val avatarStore = rememberAvatarStore()
    val model =
        remember(avatarUrl, accountId, avatarStore) {
            avatarUrl?.takeIf { it.isNotBlank() }?.let { avatarModel(it, accountId, avatarStore) }
        }
    Box(
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        if (!model.isNullOrBlank()) {
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                placeholder = painterResource(Res.drawable.ic_avatar_placeholder),
                error = painterResource(Res.drawable.ic_avatar_placeholder),
            )
        } else {
            Image(
                painter = painterResource(Res.drawable.ic_avatar_placeholder),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

internal fun avatarModel(
    avatarUrl: String,
    accountId: String? = null,
    avatarStore: AvatarStore? = null,
): String {
    avatarStore?.localUri(accountId, avatarUrl)?.let { localUri ->
        if (localUri.startsWith("data:")) return localUri
        val separator = if (localUri.contains('?')) '&' else '?'
        val version = avatarUrl.hashCode().toUInt().toString(16)
        return "$localUri${separator}avatar=$version"
    }
    if (avatarUrl.startsWith("http://") || avatarUrl.startsWith("https://")) {
        return avatarUrl
    }
    return "${serverBaseUrl().trimEnd('/')}/${avatarUrl.trimStart('/')}"
}
