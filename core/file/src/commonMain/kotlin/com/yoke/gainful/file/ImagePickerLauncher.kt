package com.yoke.gainful.file

import androidx.compose.runtime.Composable

const val MAX_IMAGE_PICK_BYTES = 20 * 1024 * 1024

sealed interface ImagePickResult {
    data class Success(val bytes: ByteArray, val fileName: String) : ImagePickResult

    data object Cancelled : ImagePickResult

    data object TooLarge : ImagePickResult

    data object Failed : ImagePickResult
}

@Composable
expect fun rememberImagePickerLauncher(onResult: (ImagePickResult) -> Unit): ImagePickerLauncher

@Composable
expect fun rememberCameraLauncher(
    onResult: (ImagePickResult) -> Unit,
    accountId: String? = null,
): ImagePickerLauncher

@Composable
expect fun isCameraAvailable(): Boolean

interface ImagePickerLauncher {
    fun launch()
}
