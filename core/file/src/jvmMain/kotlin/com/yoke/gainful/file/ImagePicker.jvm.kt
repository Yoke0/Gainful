package com.yoke.gainful.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import gainful.core.file.generated.resources.Res
import gainful.core.file.generated.resources.image_picker_title
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import java.awt.FileDialog

@Composable
actual fun rememberImagePickerLauncher(onResult: (ImagePickResult) -> Unit): ImagePickerLauncher {
    val title = stringResource(Res.string.image_picker_title)
    val currentOnResult = rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()
    return remember(title, scope) {
        object : ImagePickerLauncher {
            private var picking = false

            override fun launch() {
                if (picking) return
                picking = true
                // Show the modal AWT dialog on the Swing main dispatcher. Launching it on the
                // composition scope's FlushCoroutineDispatcher re-enters its task queue while the
                // dialog pumps events, which runs the coroutine twice and corrupts coroutine state.
                scope.launch(Dispatchers.Main) {
                    try {
                        val result =
                            try {
                                val dialog = createFileDialog(title, FileDialog.LOAD)
                                dialog.setExtensionFilter(IMAGE_EXTENSIONS)
                                dialog.isVisible = true
                                val selectedFile = dialog.selectedFile()
                                if (selectedFile == null) {
                                    ImagePickResult.Cancelled
                                } else {
                                    withContext(Dispatchers.IO) {
                                        when {
                                            !selectedFile.isFile ||
                                                !selectedFile.name.hasExtension(IMAGE_EXTENSIONS) -> {
                                                ImagePickResult.Failed
                                            }

                                            selectedFile.length() > MAX_IMAGE_PICK_BYTES -> {
                                                ImagePickResult.TooLarge
                                            }

                                            else -> {
                                                try {
                                                    ImagePickResult.Success(selectedFile.readBytes(), selectedFile.name)
                                                } catch (cancelled: CancellationException) {
                                                    throw cancelled
                                                } catch (_: Exception) {
                                                    ImagePickResult.Failed
                                                }
                                            }
                                        }
                                    }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                ImagePickResult.Failed
                            }
                        currentOnResult.value(result)
                    } finally {
                        picking = false
                    }
                }
            }
        }
    }
}

@Composable
actual fun rememberCameraLauncher(
    onResult: (ImagePickResult) -> Unit,
    accountId: String?,
): ImagePickerLauncher {
    val currentOnResult = rememberUpdatedState(onResult)
    return remember {
        object : ImagePickerLauncher {
            override fun launch() {
                currentOnResult.value(ImagePickResult.Failed)
            }
        }
    }
}

@Composable
actual fun isCameraAvailable(): Boolean = false
