package com.yoke.gainful.file

import androidx.compose.runtime.Composable

@Composable
expect fun rememberAvatarStore(): AvatarStore

internal expect fun fileUri(path: String): String
