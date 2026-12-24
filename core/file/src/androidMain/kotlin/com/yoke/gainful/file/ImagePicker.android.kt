package com.yoke.gainful.file

import android.content.ContentResolver
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

@Composable
actual fun rememberImagePickerLauncher(onResult: (ImagePickResult) -> Unit): ImagePickerLauncher {
    val context = LocalContext.current
    val currentOnResult = rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) {
                currentOnResult.value(ImagePickResult.Cancelled)
            } else {
                scope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            readImageResult(context.contentResolver, uri)
                        }
                    currentOnResult.value(result)
                }
            }
        }
    return remember(launcher, scope) {
        object : ImagePickerLauncher {
            override fun launch() {
                launcher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }
        }
    }
}

@Composable
actual fun rememberCameraLauncher(
    onResult: (ImagePickResult) -> Unit,
    accountId: String?,
): ImagePickerLauncher {
    val context = LocalContext.current
    val currentOnResult = rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()
    var pendingFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val file = pendingFilePath?.let(::File)
            pendingFilePath = null
            if (!success || file == null || !file.exists()) {
                file?.delete()
                currentOnResult.value(ImagePickResult.Cancelled)
            } else {
                scope.launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            try {
                                if (file.length() > MAX_IMAGE_PICK_BYTES) {
                                    ImagePickResult.TooLarge
                                } else {
                                    ImagePickResult.Success(file.readBytes(), "avatar_camera.jpg")
                                }
                            } catch (_: Exception) {
                                ImagePickResult.Failed
                            } finally {
                                file.delete()
                            }
                        }
                    currentOnResult.value(result)
                }
            }
        }
    return remember(launcher, scope, accountId) {
        object : ImagePickerLauncher {
            override fun launch() {
                try {
                    pendingFilePath?.let(::File)?.delete()
                    val safeAccountId =
                        accountId?.takeIf { id ->
                            id.isNotEmpty() && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
                        }
                    val directory =
                        if (safeAccountId != null) {
                            File(context.cacheDir, "accounts/$safeAccountId/avatar")
                        } else {
                            File(context.cacheDir, "avatar")
                        }.apply { mkdirs() }
                    val file = File.createTempFile("avatar_", ".jpg", directory)
                    pendingFilePath = file.absolutePath
                    val uri =
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                    launcher.launch(uri)
                } catch (_: Exception) {
                    pendingFilePath?.let(::File)?.delete()
                    pendingFilePath = null
                    currentOnResult.value(ImagePickResult.Failed)
                }
            }
        }
    }
}

@Composable
actual fun isCameraAvailable(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }
}

private fun readImageResult(resolver: ContentResolver, uri: Uri): ImagePickResult {
    val input =
        try {
            resolver.openInputStream(uri)
        } catch (_: Exception) {
            null
        } ?: return ImagePickResult.Failed
    return try {
        input.use { stream ->
            val bytes = stream.readUpTo(MAX_IMAGE_PICK_BYTES + 1)
            if (bytes.size > MAX_IMAGE_PICK_BYTES) {
                ImagePickResult.TooLarge
            } else {
                ImagePickResult.Success(bytes, displayName(resolver, uri) ?: "avatar.jpg")
            }
        }
    } catch (_: Exception) {
        ImagePickResult.Failed
    }
}

private fun displayName(resolver: ContentResolver, uri: Uri): String? =
    try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

private fun InputStream.readUpTo(limit: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (total < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - total))
        if (read <= 0) break
        output.write(buffer, 0, read)
        total += read
    }
    return output.toByteArray()
}
