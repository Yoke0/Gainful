package com.yoke.gainful.file

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import okio.FileSystem
import java.io.File

internal fun avatarCacheRootPath(context: Context): String =
    File(context.cacheDir, "accounts").absolutePath

@Composable
actual fun rememberAvatarStore(): AvatarStore {
    val context = LocalContext.current
    return remember(context) { FileAvatarStore(avatarCacheRootPath(context), FileSystem.SYSTEM) }
}

internal actual fun fileUri(path: String): String = File(path).toURI().toString()
