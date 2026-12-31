@file:OptIn(ExperimentalForeignApi::class)

package com.yoke.gainful.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import okio.FileSystem
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

internal fun avatarCacheRootPath(): String {
    val directory =
        NSFileManager.defaultManager.URLForDirectory(
            directory = NSCachesDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )
    return "${requireNotNull(directory?.path)}/accounts"
}

@Composable
actual fun rememberAvatarStore(): AvatarStore = remember { FileAvatarStore(avatarCacheRootPath(), FileSystem.SYSTEM) }

internal actual fun fileUri(path: String): String =
    NSURL.fileURLWithPath(path).absoluteString ?: "file://$path"
