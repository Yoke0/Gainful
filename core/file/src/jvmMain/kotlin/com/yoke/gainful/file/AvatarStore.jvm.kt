package com.yoke.gainful.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.yoke.gainful.common.desktopAppDataDirectory
import okio.FileSystem
import java.io.File

internal fun avatarCacheRootPath(): String =
    File(desktopAppDataDirectory(), "cache/accounts").absolutePath

@Composable
actual fun rememberAvatarStore(): AvatarStore = remember { FileAvatarStore(avatarCacheRootPath(), FileSystem.SYSTEM) }

internal actual fun fileUri(path: String): String = File(path).toURI().toString()
